package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.HeldPayment;
import bh.beyonmoney.cardsystem.staff.HeldPaymentStatus;
import bh.beyonmoney.cardsystem.staff.ProcessorOutcome;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.function.Supplier;

/**
 * A payment that leaves the wallet but does not reach the merchant. After the configured time the
 * processor either returns the money by itself or it stays stuck for the Cards team to refund.
 */
@Service
public class HeldPaymentService {

    private static final Logger log = LoggerFactory.getLogger(HeldPaymentService.class);

    /** Runs one payment in its own transaction, so a payment that fails cannot undo the others. */
    private TransactionTemplate eachPayment;

    private final HeldPaymentRepository heldPayments;
    private final CardTransactionRepository transactions;
    private final CardRepository cardRepository;
    private final WalletRepository walletRepository;
    private final SettingsService settingsService;
    private final AuditService auditService;

    public HeldPaymentService(HeldPaymentRepository heldPayments,
                              CardTransactionRepository transactions,
                              CardRepository cardRepository,
                              WalletRepository walletRepository,
                              SettingsService settingsService,
                              AuditService auditService) {
        this.heldPayments = heldPayments;
        this.transactions = transactions;
        this.cardRepository = cardRepository;
        this.walletRepository = walletRepository;
        this.settingsService = settingsService;
        this.auditService = auditService;
    }

    @Autowired(required = false)
    void setTransactionManager(PlatformTransactionManager manager) {
        TransactionTemplate template = new TransactionTemplate(manager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.eachPayment = template;
    }

    /** Takes the money from the wallet and keeps the payment on hold until the return time. */
    @Transactional
    public PurchaseResult create(String cardRef, String merchant, BigDecimal amount, ProcessorOutcome outcome) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();

        if (amount == null || amount.signum() <= 0 || amount.scale() > 3) {
            throw new IllegalArgumentException("Enter a valid amount");
        }
        String cleanMerchant = merchant == null ? "" : merchant.trim();
        if (cleanMerchant.isEmpty() || cleanMerchant.length() > 100) {
            throw new IllegalArgumentException("Enter the merchant name (up to 100 characters)");
        }
        if (BlockRuleService.cannotBeUsed(card)) {
            return new PurchaseResult(false, BlockRuleService.CARD_NOT_USABLE, wallet.getBalance());
        }
        // The balance check and the debit are one atomic update, like the ATM.
        if (walletRepository.charge(wallet.getId(), amount) == 0) {
            return new PurchaseResult(false, "Declined: not enough balance.", wallet.getBalance());
        }

        LocalDateTime now = LocalDateTime.now();
        CardTransaction payment = transactions.save(
                CardTransaction.heldPurchase(card.getId(), amount, cleanMerchant, now));
        int holdMinutes = settingsService.intValue("held_release_minutes", 60);
        heldPayments.save(new HeldPayment(payment.getId(), outcome, now.plusMinutes(holdMinutes)));

        return new PurchaseResult(true, "Paid " + amount.toPlainString() + " BHD to " + cleanMerchant
                + ". The merchant has not received it yet.", wallet.getBalance().subtract(amount));
    }

    /**
     * Called every minute: handles every held payment whose time has come. Returns how many it moved.
     * Each payment has its own transaction: one payment with a problem is logged and skipped, and the others
     * are still handled (in one shared transaction, one bad payment would cancel the return of all of them).
     */
    public int processDue() {
        LocalDateTime now = LocalDateTime.now();
        int moved = 0;
        for (HeldPayment held : heldPayments.findByStatusAndReleaseDueAtLessThanEqual(HeldPaymentStatus.HOLD, now)) {
            try {
                if (Boolean.TRUE.equals(inOwnTransaction(() -> processOne(held, now)))) {
                    moved++;
                }
            } catch (RuntimeException e) {
                log.warn("Held payment {} was skipped: {}", held.getId(), e.getMessage());
            }
        }
        return moved;
    }

    private boolean processOne(HeldPayment held, LocalDateTime now) {
        return held.getProcessorOutcome() == ProcessorOutcome.RETURNS ? release(held, now) : sendToReview(held);
    }

    private <T> T inOwnTransaction(Supplier<T> work) {
        return eachPayment == null ? work.get() : eachPayment.execute(status -> work.get());
    }

    /** The processor returns the money: it goes back to the wallet and the payment is closed. */
    private boolean release(HeldPayment held, LocalDateTime now) {
        // Only one caller can move the row out of HOLD; the other gets 0 and does nothing.
        if (heldPayments.markReleased(held.getId(), now) == 0) {
            return false;
        }
        CardTransaction original = transactions.findById(held.getTransactionId()).orElseThrow();

        giveBack(held, original, now);
        transactions.changeStatus(original.getId(), "HOLD", "RELEASED");

        auditService.log(null, ActorRole.SYSTEM, AuditAction.HELD_RELEASED,
                "Returned " + original.getAmount().toPlainString() + " BHD to the wallet for "
                        + original.getTxReference(), about(original));
        return true;
    }

    /** The customer and card of a payment, for the audit log. */
    private AuditContext about(CardTransaction payment) {
        UUID customerId = cardRepository.findById(payment.getCardId()).map(Card::getCustomerId).orElse(null);
        return AuditContext.of(customerId, payment.getCardId(), null, null);
    }

    /**
     * The Cards team refunds a payment the processor did not return. It works once: the first call moves the
     * payment from NEEDS_REVIEW to REFUNDED, a second call finds it moved and is refused. Returns the amount.
     */
    @Transactional
    public BigDecimal refund(UUID heldPaymentId) {
        if (heldPayments.markRefunded(heldPaymentId) == 0) {
            throw new IllegalArgumentException("This payment is not waiting for a refund. It was already refunded or returned");
        }
        HeldPayment held = heldPayments.findById(heldPaymentId).orElseThrow();
        CardTransaction original = transactions.findById(held.getTransactionId()).orElseThrow();

        giveBack(held, original, LocalDateTime.now());
        transactions.changeStatus(original.getId(), "NEEDS_REVIEW", "REFUNDED");
        return original.getAmount();
    }

    /** The money goes back to the wallet and a REFUND transaction, linked to the payment, records it. */
    private void giveBack(HeldPayment held, CardTransaction original, LocalDateTime now) {
        Card card = cardRepository.findById(original.getCardId()).orElseThrow();
        if (walletRepository.credit(card.getWalletId(), original.getAmount()) == 0)
        {
            // Never mark a payment as returned when no wallet received the money.
            throw new IllegalStateException("Wallet not found for payment " + original.getTxReference());
        }

        // make the new transaction from the old one !!
        CardTransaction refund = transactions.save(CardTransaction.refundOf(original, now));
        heldPayments.linkRefund(held.getId(), refund.getId());
    }

    /** The processor did not return it: the Agent can now ask the Cards team for a refund. */
    private boolean sendToReview(HeldPayment held) {
        if (heldPayments.markNeedsReview(held.getId()) == 0) {
            return false;
        }
        CardTransaction original = transactions.findById(held.getTransactionId()).orElseThrow();
        transactions.changeStatus(original.getId(), "HOLD", "NEEDS_REVIEW");

        auditService.log(null, ActorRole.SYSTEM, AuditAction.HELD_NEEDS_REVIEW,
                "Payment " + original.getTxReference() + " was not returned and needs a refund", about(original));
        return true;
    }
}
