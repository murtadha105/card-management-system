package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.ProcessorOutcome;
import bh.beyonmoney.cardsystem.staff.TxType;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * The demo merchant ("Noon Online"). The buttons of the page decide what the processor does:
 * the payment succeeds, or it is held and the processor returns it or does not.
 */
@Service
public class ShopService {

    public static final String MERCHANT = "Noon Online";
    public static final String INVALID_AMOUNT =
            "Enter an amount of at least 0.100 BHD with up to 3 decimal places, for example 25.500.";

    private static final BigDecimal MINIMUM_AMOUNT = new BigDecimal("0.100");

    public enum Mode { SUCCESS, HELD_RETURNS, HELD_NOT_RETURNED }

    /** One held payment as the demo page shows it. */
    public record HeldRow(String reference, String amount, String status, String note) { }

    private final HeldPaymentService heldPaymentService;
    private final CardRepository cardRepository;
    private final WalletRepository walletRepository;
    private final CardTransactionRepository transactions;
    private final HeldPaymentRepository heldPayments;
    private final SettingsService settingsService;

    public ShopService(HeldPaymentService heldPaymentService,
                       CardRepository cardRepository,
                       WalletRepository walletRepository,
                       CardTransactionRepository transactions,
                       HeldPaymentRepository heldPayments,
                       SettingsService settingsService) {
        this.heldPaymentService = heldPaymentService;
        this.cardRepository = cardRepository;
        this.walletRepository = walletRepository;
        this.transactions = transactions;
        this.heldPayments = heldPayments;
        this.settingsService = settingsService;
    }

    public int holdMinutes() {
        return settingsService.intValue("held_release_minutes", 60);
    }

    @Transactional
    public PurchaseResult pay(String cardRef, BigDecimal amount, Mode mode) {
        // The lock must be the first read: a second payment waits here and then sees the first one in the total.
        Card card = cardRepository.findByCardRefForUpdate(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();
        if (amount == null || amount.compareTo(MINIMUM_AMOUNT) < 0 || amount.scale() > 3) {
            throw new IllegalArgumentException(INVALID_AMOUNT);
        }

        // The same payment again inside the window is most likely a double click, so it is refused.
        int waitSeconds = settingsService.intValue("duplicate_payment_seconds", 45);
        LocalDateTime since = LocalDateTime.now().minusSeconds(waitSeconds);
        if (transactions.existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(
                card.getId(), TxType.PURCHASE, MERCHANT, amount, since)) {
            return new PurchaseResult(false, "This looks like a duplicate payment, so it was not taken. "
                    + "If you want to pay again, wait " + waitSeconds + " seconds.", wallet.getBalance());
        }

        if (card.getStatus() != CardStatus.ACTIVE) {
            return new PurchaseResult(false, "Declined: the card is " + card.getStatus() + ".", wallet.getBalance());
        }

        // Every button is checked, because a stuck payment also takes the money from the wallet.
        BigDecimal remaining = card.getDailyTotalLimit()
                .subtract(transactions.sumSpentSince(card.getId(), LocalDate.now().atStartOfDay()));
        if (amount.compareTo(remaining) > 0) {
            return new PurchaseResult(false, DailyCardLimit.exceededMessage(card.getDailyTotalLimit(), remaining),
                    wallet.getBalance());
        }

        if (mode != Mode.SUCCESS) {
            ProcessorOutcome outcome = mode == Mode.HELD_RETURNS ? ProcessorOutcome.RETURNS : ProcessorOutcome.NOT_RETURNED;
            return heldPaymentService.create(cardRef, MERCHANT, amount, outcome);
        }

        if (walletRepository.charge(wallet.getId(), amount) == 0) {
            return new PurchaseResult(false, "Declined: not enough balance.", wallet.getBalance());
        }
        transactions.save(new CardTransaction(card.getId(), TxType.PURCHASE, amount, MERCHANT, LocalDateTime.now()));
        return new PurchaseResult(true, "Paid " + amount.toPlainString() + " BHD to " + MERCHANT + ".",
                wallet.getBalance().subtract(amount));
    }

    /** The latest held payments of the card, so the page shows what happened to them. */
    @Transactional(readOnly = true)
    public List<HeldRow> heldFor(String cardRef) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        DateTimeFormatter time = DateTimeFormatter.ofPattern("HH:mm");
        return heldPayments.findForCard(card.getId()).stream()
                .limit(5)
                .map(h -> {
                    CardTransaction tx = transactions.findById(h.getTransactionId()).orElseThrow();
                    String note = switch (h.getStatus()) {
                        case HOLD -> "Due at " + h.getReleaseDueAt().format(time) + ", processor "
                                + (h.getProcessorOutcome() == ProcessorOutcome.RETURNS
                                ? "will return it" : "will not return it");
                        case RELEASED -> "Returned to the wallet";
                        case NEEDS_REVIEW -> "Not returned, waiting for a refund request";
                        case REFUNDED -> "Refunded by the Cards team";
                    };
                    return new HeldRow(tx.getTxReference(), tx.getAmount().toPlainString(), h.getStatus().name(), note);
                })
                .toList();
    }
}
