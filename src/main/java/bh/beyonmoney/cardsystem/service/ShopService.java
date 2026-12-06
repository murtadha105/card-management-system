package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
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

    public static final String INVALID_TOP_UP =
            "Enter a top-up of 0.100 to 1000 BHD with up to 3 decimal places, for example 10.000.";

    private static final BigDecimal MAXIMUM_TOP_UP = new BigDecimal("1000");

    public enum Mode { SUCCESS, HELD_RETURNS, HELD_NOT_RETURNED }

    private final HeldPaymentService heldPaymentService;
    private final CardRepository cardRepository;
    private final WalletRepository walletRepository;
    private final CardTransactionRepository transactions;
    private final SettingsService settingsService;

    public ShopService(HeldPaymentService heldPaymentService,
                       CardRepository cardRepository,
                       WalletRepository walletRepository,
                       CardTransactionRepository transactions,
                       SettingsService settingsService) {
        this.heldPaymentService = heldPaymentService;
        this.cardRepository = cardRepository;
        this.walletRepository = walletRepository;
        this.transactions = transactions;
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

        // The card comes first, so a blocked card is never told to wait and try again.
        if (BlockRuleService.cannotBeUsed(card)) {
            return new PurchaseResult(false, BlockRuleService.CARD_NOT_USABLE, wallet.getBalance());
        }

        // The same payment again inside the window is most likely a double click, so it is refused.
        int waitSeconds = settingsService.intValue("duplicate_payment_seconds", 45);
        LocalDateTime since = LocalDateTime.now().minusSeconds(waitSeconds);
        if (transactions.existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(
                card.getId(), TxType.PURCHASE, MERCHANT, amount, since)) {
            return new PurchaseResult(false, "This looks like a duplicate payment, so it was not taken. "
                    + "If you want to pay again, wait " + waitSeconds + " seconds.", wallet.getBalance());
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

    /**
     * Plays the customer topping up the wallet from the Beyon Money app, which is outside this project. It works on
     * the wallet of the card, so a closed card can be topped up too: the replacement waits for exactly this.
     * The top-up is saved as a transaction, so the balance still matches the history.
     */
    @Transactional
    public PurchaseResult topUp(String cardRef, BigDecimal amount) {
        Card card = cardRepository.findByCardRefForUpdate(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        // A replaced card is finished: the customer now uses the new card, so nothing is done through the old one.
        // A closed card still works here, because its replacement may be waiting for the fee.
        if (card.getStatus() == CardStatus.REPLACED) {
            throw new IllegalArgumentException("This card was replaced. Use the new card for the wallet");
        }
        if (amount == null || amount.compareTo(MINIMUM_AMOUNT) < 0 || amount.compareTo(MAXIMUM_TOP_UP) > 0
                || amount.scale() > 3) {
            throw new IllegalArgumentException(INVALID_TOP_UP);
        }
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();
        if (walletRepository.credit(wallet.getId(), amount) == 0) {
            throw new IllegalArgumentException("Wallet not found");
        }
        transactions.save(new CardTransaction(card.getId(), TxType.TOP_UP, amount,
                "Wallet top-up (demo)", LocalDateTime.now()));
        BigDecimal balanceAfter = wallet.getBalance().add(amount);
        return new PurchaseResult(true, "Added " + amount.toPlainString() + " BHD to the wallet. Balance: "
                + balanceAfter.toPlainString() + " BHD.", balanceAfter);
    }
}
