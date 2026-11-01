package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxType;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * An ATM withdrawal: checks the card and the balance, takes the money from the wallet once,
 * saves the transaction and then lets the block rules (R2, R3) look at it.
 */
@Service
public class AtmService {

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
        Card card = cardRepository.findByCardRef(cardRef)
                .orElseThrow(() -> new IllegalArgumentException("Card not found"));
        Wallet wallet = walletRepository.findById(card.getWalletId()).orElseThrow();

        if (amount == null || amount.signum() <= 0 || amount.scale() > 3) {
            throw new IllegalArgumentException("Enter a valid amount");
        }
        if (card.getStatus() != CardStatus.ACTIVE) {
            return new AtmResult(false, false, "Declined: the card is " + card.getStatus() + ".", wallet.getBalance());
        }
        if (amount.compareTo(card.getDailyAtmLimit()) > 0) {
            return new AtmResult(false, false, "Declined: more than the daily ATM limit ("
                    + card.getDailyAtmLimit().toPlainString() + " BHD).", wallet.getBalance());
        }
        // The balance check and the debit are one atomic update, so two withdrawals can never overdraw the wallet.
        if (walletRepository.charge(wallet.getId(), amount) == 0) {
            return new AtmResult(false, false, "Declined: not enough balance.", wallet.getBalance());
        }

        CardTransaction withdrawal = transactionRepository.save(new CardTransaction(
                card.getId(), TxType.ATM_WITHDRAWAL, amount, "ATM withdrawal", TERMINAL, LocalDateTime.now()));
        BigDecimal balanceAfter = wallet.getBalance().subtract(amount);

        String blockMessage = blockRuleService.checkWithdrawalRules(card, withdrawal);
        if (blockMessage != null) {
            return new AtmResult(true, true, "Approved " + amount.toPlainString() + " BHD. " + blockMessage, balanceAfter);
        }
        return new AtmResult(true, false, "Approved " + amount.toPlainString() + " BHD.", balanceAfter);
    }
}
