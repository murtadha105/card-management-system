package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * An ATM withdrawal: checks the card, the daily limit and the balance, lets rule R2 look at it,
 * then takes the money from the wallet once and saves the transaction.
 */
@Service
public class AtmService {

    public static final String WHOLE_AMOUNT = "Enter a whole amount in BHD, for example 450.";

    private static final String TERMINAL = "ATM-DEMO-01";

    private final CardRepository cardRepository;
    private final WalletRepository walletRepository;
    private final CardTransactionRepository transactionRepository;
    private final BlockRuleService blockRuleService;

    public AtmService(CardRepository cardRepository,
                      WalletRepository walletRepository,
                      CardTransactionRepository transactionRepository,
                      BlockRuleService blockRuleService) {
        this.cardRepository = cardRepository;
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.blockRuleService = blockRuleService;
    }

    /** The cards of the ATM page. No customer names: the page is public and shows test cards only. */
    @Transactional(readOnly = true)
    public List<SimulatorState.Option> cards() {
        return cardRepository.findAll().stream()
                .sorted(Comparator.comparing(Card::getLast4))
                .map(c -> new SimulatorState.Option(c.getCardRef(), "Test card •••• " + c.getLast4(), c.getStatus().name()))
                .toList();
    }

    /** The wallet balance, shown only after the PIN was accepted. */
    @Transactional(readOnly = true)
    public BigDecimal balance(String cardRef) {
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        return walletRepository.findById(card.getWalletId()).orElseThrow().getBalance();
    }

    @Transactional
    public AtmResult withdraw(String cardRef, BigDecimal amount) {
        // The lock must be the first read: a second withdrawal waits here and then sees the first one in the total.
        Card card = cardRepository.findByCardRefForUpdate(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();

        if (card.getStatus() != CardStatus.ACTIVE) {
            return new AtmResult(false, false, BlockRuleService.CARD_NOT_USABLE, wallet.getBalance());
        }
        // An ATM pays out whole dinars only.
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException(WHOLE_AMOUNT);
        }
        // Both limits are for the whole day. Going over one declines the withdrawal only, the card stays active.
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        BigDecimal atmRemaining = card.getDailyAtmLimit().subtract(transactionRepository.sumAmountSince(
                card.getId(), TxType.ATM_WITHDRAWAL, TxStatus.SUCCESSFUL, startOfDay));
        BigDecimal totalRemaining = card.getDailyTotalLimit()
                .subtract(transactionRepository.sumSpentSince(card.getId(), startOfDay));
        if (amount.compareTo(atmRemaining.min(totalRemaining)) > 0) {
            // The message names the limit that is lower, so the amount it offers can really be withdrawn.
            String message = atmRemaining.compareTo(totalRemaining) <= 0
                    ? dailyLimitMessage(card.getDailyAtmLimit(), atmRemaining)
                    : DailyCardLimit.exceededMessage(card.getDailyTotalLimit(), totalRemaining);
            return new AtmResult(false, false, message, wallet.getBalance());
        }
        if (amount.compareTo(wallet.getBalance()) > 0) {
            return new AtmResult(false, false, "Declined: not enough balance.", wallet.getBalance());
        }
        // R2 runs last, so only an attempt that would really take money can block the card.
        String tooOften = blockRuleService.blockIfWithdrawingTooOften(card, amount, TERMINAL);
        if (tooOften != null) {
            return new AtmResult(false, true, tooOften, wallet.getBalance());
        }
        // The balance check and the debit are one atomic update, so two withdrawals can never overdraw the wallet.
        if (walletRepository.charge(wallet.getId(), amount) == 0) {
            return new AtmResult(false, false, "Declined: not enough balance.", wallet.getBalance());
        }

        transactionRepository.save(new CardTransaction(
                card.getId(), TxType.ATM_WITHDRAWAL, amount, "ATM withdrawal", TERMINAL, LocalDateTime.now()));
        BigDecimal balanceAfter = wallet.getBalance().subtract(amount);
        return new AtmResult(true, false, "Approved " + amount.toPlainString() + " BHD.", balanceAfter);
    }

    private String dailyLimitMessage(BigDecimal limit, BigDecimal remaining) {
        if (remaining.signum() <= 0) {
            return "You have reached your daily ATM limit of " + plain(limit)
                    + " BHD. For a higher amount, please visit a branch.";
        }
        return "This amount exceeds your daily ATM limit. You can withdraw up to " + plain(remaining)
                + " BHD today. For a higher amount, please visit a branch.";
    }

    private String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
