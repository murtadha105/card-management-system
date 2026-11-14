package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The balance after each transaction is worked out backwards from the balance the wallet has now. */
class WalletBalanceTrailTest {

    private static void set(CardTransaction t, String field, Object value) throws Exception {
        Field f = CardTransaction.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(t, value);
    }

    private static CardTransaction tx(int id, TxType type, String amount, TxStatus status) throws Exception {
        CardTransaction t = new CardTransaction(uid(1), type, new BigDecimal(amount), "Shop", "T-1", LocalDateTime.now());
        set(t, "id", uid(id));
        set(t, "status", status);
        return t;
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Test
    @DisplayName("Top-up, ATM withdrawal and fee: each balance is the one right after that transaction")
    void balancesAfterEachTransaction() throws Exception {
        // the wallet holds 100.000 now; the newest transaction is the fee
        List<CardTransaction> newestFirst = List.of(
                tx(3, TxType.FEE, "5.500", TxStatus.SUCCESSFUL),
                tx(2, TxType.ATM_WITHDRAWAL, "50", TxStatus.SUCCESSFUL),
                tx(1, TxType.TOP_UP, "150", TxStatus.SUCCESSFUL));

        Map<UUID, BigDecimal> after = WalletBalanceTrail.balancesAfter(bd("100.000"), newestFirst);

        assertEquals(0, bd("100.000").compareTo(after.get(uid(3))), "after the fee");
        assertEquals(0, bd("105.500").compareTo(after.get(uid(2))), "after the withdrawal");
        assertEquals(0, bd("155.500").compareTo(after.get(uid(1))), "after the top-up");
    }

    @Test
    @DisplayName("A declined transaction moves nothing, a failed ATM attempt moves nothing")
    void declinedMovesNothing() throws Exception {
        List<CardTransaction> newestFirst = List.of(
                tx(3, TxType.ATM_WITHDRAWAL, "500", TxStatus.DECLINED),
                tx(2, TxType.PURCHASE, "30", TxStatus.DECLINED),
                tx(1, TxType.TOP_UP, "40", TxStatus.SUCCESSFUL));

        Map<UUID, BigDecimal> after = WalletBalanceTrail.balancesAfter(bd("40.000"), newestFirst);

        assertEquals(0, bd("40.000").compareTo(after.get(uid(3))));
        assertEquals(0, bd("40.000").compareTo(after.get(uid(2))));
        assertEquals(0, bd("40.000").compareTo(after.get(uid(1))));
    }

    @Test
    @DisplayName("A held payment has left the wallet; its refund is a separate transaction that gives the money back")
    void heldPaymentAndItsRefund() throws Exception {
        // wallet: 200 after the top-up, 180 after the held purchase of 20, 200 again after the refund
        List<CardTransaction> newestFirst = List.of(
                tx(3, TxType.REFUND, "20", TxStatus.SUCCESSFUL),
                tx(2, TxType.PURCHASE, "20", TxStatus.RELEASED),
                tx(1, TxType.TOP_UP, "200", TxStatus.SUCCESSFUL));

        Map<UUID, BigDecimal> after = WalletBalanceTrail.balancesAfter(bd("200.000"), newestFirst);

        assertEquals(0, bd("200.000").compareTo(after.get(uid(3))), "after the refund");
        assertEquals(0, bd("180.000").compareTo(after.get(uid(2))), "after the purchase");
        assertEquals(0, bd("200.000").compareTo(after.get(uid(1))), "after the top-up");
    }

    @Test
    @DisplayName("A payment that is still held, or waits for review, counts as money that has left")
    void holdAndNeedsReviewHaveLeft() throws Exception {
        List<CardTransaction> newestFirst = List.of(
                tx(2, TxType.PURCHASE, "13", TxStatus.NEEDS_REVIEW),
                tx(1, TxType.PURCHASE, "11", TxStatus.HOLD));

        Map<UUID, BigDecimal> after = WalletBalanceTrail.balancesAfter(bd("100.000"), newestFirst);

        assertEquals(0, bd("100.000").compareTo(after.get(uid(2))));
        assertEquals(0, bd("113.000").compareTo(after.get(uid(1))));
    }

    @Test
    @DisplayName("No transactions: nothing to show")
    void emptyList() {
        assertEquals(0, WalletBalanceTrail.balancesAfter(bd("5.000"), List.of()).size());
    }
}
