package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The balance of a wallet after each of its transactions.
 *
 * The balance is not stored per transaction, so it is worked out from the balance the wallet has now: going back from
 * the newest transaction, each transaction is taken back to see what the balance was right after it. All cards of the
 * wallet are counted (a replacement card pays from the same wallet), not only the card on the screen.
 *
 * What moves the wallet: a top-up and a refund add money; an ATM withdrawal that succeeded, a fee and a purchase take
 * money (a purchase that is held or waits for review has already left the wallet; the money comes back as a separate
 * REFUND transaction). A declined transaction moves nothing.
 */
public final class WalletBalanceTrail {

    private WalletBalanceTrail() { }

    /** How much the transaction added to the wallet (positive) or took from it (negative). */
    public static BigDecimal effect(CardTransaction t) {
        BigDecimal amount = t.getAmount();
        if (t.getStatus() == TxStatus.DECLINED) {
            return BigDecimal.ZERO;
        }
        TxType type = t.getTxType();
        if (type == TxType.TOP_UP || type == TxType.REFUND) {
            return amount;
        }
        if (type == TxType.FEE || type == TxType.PURCHASE) {
            return amount.negate();
        }
        if (type == TxType.ATM_WITHDRAWAL) {
            return t.getStatus() == TxStatus.SUCCESSFUL ? amount.negate() : BigDecimal.ZERO;
        }
        return BigDecimal.ZERO;
    }

    /**
     * @param currentBalance the balance of the wallet now
     * @param newestFirst    every transaction of the wallet, the newest first
     * @return the balance right after each transaction, by transaction id
     */
    public static Map<UUID, BigDecimal> balancesAfter(BigDecimal currentBalance, List<CardTransaction> newestFirst) {
        Map<UUID, BigDecimal> after = new HashMap<>();
        BigDecimal running = currentBalance;
        for (CardTransaction t : newestFirst) {
            after.put(t.getId(), running);
            running = running.subtract(effect(t));
        }
        return after;
    }
}
