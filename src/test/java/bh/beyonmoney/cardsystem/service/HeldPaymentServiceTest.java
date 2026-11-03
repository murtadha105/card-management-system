package bh.beyonmoney.cardsystem.service;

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
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Case 2, the held payment: a purchase is held for an hour, then the money goes back automatically, or the payment
 * is marked NEEDS_REVIEW when the processor did not return it.
 */
class HeldPaymentServiceTest {

    private HeldPaymentRepository held;
    private CardTransactionRepository tx;
    private CardRepository cards;
    private WalletRepository wallets;
    private SettingsService settings;
    private AuditService audit;
    private Card card;
    private Wallet wallet;

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = CardTransaction.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    /** chargeResult is what the wallet reports: 1 = the money was taken, 0 = not enough balance. */
    private HeldPaymentService build(CardStatus status, int chargeResult) {
        held = mock(HeldPaymentRepository.class);
        tx = mock(CardTransactionRepository.class);
        cards = mock(CardRepository.class);
        wallets = mock(WalletRepository.class);
        settings = mock(SettingsService.class);
        audit = mock(AuditService.class);
        card = mock(Card.class);
        wallet = mock(Wallet.class);

        when(card.getId()).thenReturn(11L);
        when(card.getWalletId()).thenReturn(22L);
        when(card.getStatus()).thenReturn(status);
        when(wallet.getId()).thenReturn(22L);
        when(wallet.getBalance()).thenReturn(new BigDecimal("500.000"));
        when(cards.findByCardRef("CARD-1")).thenReturn(Optional.of(card));
        when(cards.findById(11L)).thenReturn(Optional.of(card));
        when(wallets.findById(22L)).thenReturn(Optional.of(wallet));
        when(wallets.charge(anyLong(), any())).thenReturn(chargeResult);
        when(wallets.credit(anyLong(), any())).thenReturn(1);
        when(settings.intValue("held_release_minutes", 60)).thenReturn(1);
        return new HeldPaymentService(held, tx, cards, wallets, settings, audit);
    }

    private CardTransaction original() throws Exception {
        CardTransaction t = CardTransaction.heldPurchase(11L, new BigDecimal("85.750"), "Noon Online", LocalDateTime.now());
        set(t, "id", 500L);
        set(t, "txReference", "TXN-1");
        return t;
    }

    private HeldPayment due(long id, ProcessorOutcome outcome) {
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(id);
        when(h.getTransactionId()).thenReturn(500L);
        when(h.getProcessorOutcome()).thenReturn(outcome);
        return h;
    }

    private void arrangeDue(HeldPayment... items) throws Exception {
        when(held.findByStatusAndReleaseDueAtLessThanEqual(eq(HeldPaymentStatus.HOLD), any())).thenReturn(List.of(items));
        when(tx.findById(500L)).thenReturn(Optional.of(original()));
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", 777L);
            return t;
        });
    }

    // ------------------------------------------------------------------ creating a held payment

    @Test
    @DisplayName("A purchase is saved as HOLD and the merchant name is trimmed")
    void purchaseIsSavedAsHold() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", 600L);
            return t;
        });

        s.create("CARD-1", "  Noon Online ", new BigDecimal("85.750"), ProcessorOutcome.NOT_RETURNED);

        verify(wallets).charge(22L, new BigDecimal("85.750"));
        ArgumentCaptor<CardTransaction> saved = ArgumentCaptor.forClass(CardTransaction.class);
        verify(tx).save(saved.capture());
        assertEquals(TxStatus.HOLD, saved.getValue().getStatus());
        assertEquals(TxType.PURCHASE, saved.getValue().getTxType());
        assertEquals("Noon Online", saved.getValue().getMerchant());
    }

    @Test
    @DisplayName("The held row is linked to the payment, keeps the processor outcome and is due after the setting (1 minute here)")
    void heldRowIsLinkedAndDueAfterTheSetting() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", 600L);
            return t;
        });
        LocalDateTime before = LocalDateTime.now();

        s.create("CARD-1", "Noon Online", new BigDecimal("85.750"), ProcessorOutcome.NOT_RETURNED);

        ArgumentCaptor<HeldPayment> row = ArgumentCaptor.forClass(HeldPayment.class);
        verify(held).save(row.capture());
        assertEquals(600L, row.getValue().getTransactionId());
        assertEquals(ProcessorOutcome.NOT_RETURNED, row.getValue().getProcessorOutcome());
        assertEquals(HeldPaymentStatus.HOLD, row.getValue().getStatus());
        assertFalse(row.getValue().getReleaseDueAt().isBefore(before.plusMinutes(1)));
        assertTrue(row.getValue().getReleaseDueAt().isBefore(before.plusMinutes(2)));
    }

    @Test
    @DisplayName("An approved payment reports the balance after it: 500.000 - 85.750 = 414.250")
    void approvedPaymentReportsTheBalanceAfter() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", 600L);
            return t;
        });

        PurchaseResult r = s.create("CARD-1", "Noon Online", new BigDecimal("85.750"), ProcessorOutcome.NOT_RETURNED);

        assertTrue(r.approved());
        assertEquals(0, new BigDecimal("414.250").compareTo(r.balanceAfter()));
    }

    @Test
    @DisplayName("A blocked card is declined and nothing is charged or saved")
    void blockedCardIsDeclined() {
        HeldPaymentService s = build(CardStatus.BLOCKED_PIN, 1);

        PurchaseResult r = s.create("CARD-1", "Noon", new BigDecimal("10.000"), ProcessorOutcome.RETURNS);

        assertFalse(r.approved());
        assertTrue(r.message().startsWith("Declined: the card is"));
        verify(wallets, never()).charge(anyLong(), any());
        verify(tx, never()).save(any());
    }

    @Test
    @DisplayName("Not enough balance: declined and nothing is saved")
    void notEnoughBalanceIsDeclined() {
        HeldPaymentService s = build(CardStatus.ACTIVE, 0);

        PurchaseResult r = s.create("CARD-1", "Noon", new BigDecimal("9999.000"), ProcessorOutcome.RETURNS);

        assertFalse(r.approved());
        assertTrue(r.message().contains("not enough balance"));
        verify(tx, never()).save(any());
        verify(held, never()).save(any());
    }

    @Test
    @DisplayName("A bad amount (zero, or more than 3 decimals) is refused")
    void badAmountIsRefused() {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);

        assertThrows(IllegalArgumentException.class, () -> s.create("CARD-1", "Noon", new BigDecimal("0"), ProcessorOutcome.RETURNS));
        assertThrows(IllegalArgumentException.class, () -> s.create("CARD-1", "Noon", new BigDecimal("1.2345"), ProcessorOutcome.RETURNS));
    }

    @Test
    @DisplayName("An empty or too long merchant name is refused")
    void badMerchantIsRefused() {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);

        assertThrows(IllegalArgumentException.class, () -> s.create("CARD-1", "  ", new BigDecimal("5"), ProcessorOutcome.RETURNS));
        assertThrows(IllegalArgumentException.class, () -> s.create("CARD-1", "x".repeat(101), new BigDecimal("5"), ProcessorOutcome.RETURNS));
    }

    // ------------------------------------------------------------------ the scheduler: payments that are due

    @Test
    @DisplayName("Due payment the processor returns: wallet credited and a REFUND transaction linked to the original")
    void duePaymentIsReturnedToTheWallet() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(1L, ProcessorOutcome.RETURNS));
        when(held.markReleased(eq(1L), any())).thenReturn(1);

        int moved = s.processDue();

        verify(wallets).credit(22L, new BigDecimal("85.750"));
        ArgumentCaptor<CardTransaction> refund = ArgumentCaptor.forClass(CardTransaction.class);
        verify(tx).save(refund.capture());
        assertEquals(TxType.REFUND, refund.getValue().getTxType());
        assertEquals(Long.valueOf(500L), refund.getValue().getRelatedTxId());
        assertEquals(TxStatus.SUCCESSFUL, refund.getValue().getStatus());
        verify(held).linkRefund(1L, 777L);
        verify(tx).changeStatus(500L, "HOLD", "RELEASED");
        verify(audit).log(isNull(), eq(ActorRole.SYSTEM), eq(AuditAction.HELD_RELEASED), contains("TXN-1"),
                argThat(c -> Long.valueOf(11L).equals(c.cardId())));
        assertEquals(1, moved);
    }

    @Test
    @DisplayName("Due payment the processor did not return: NEEDS_REVIEW, no money moves, a system audit line is written")
    void notReturnedPaymentNeedsReview() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(2L, ProcessorOutcome.NOT_RETURNED));
        when(held.markNeedsReview(2L)).thenReturn(1);

        int moved = s.processDue();

        verify(wallets, never()).credit(anyLong(), any());
        verify(tx, never()).save(any());
        verify(tx).changeStatus(500L, "HOLD", "NEEDS_REVIEW");
        verify(audit).log(isNull(), eq(ActorRole.SYSTEM), eq(AuditAction.HELD_NEEDS_REVIEW), contains("TXN-1"),
                argThat(c -> Long.valueOf(11L).equals(c.cardId())));
        assertEquals(1, moved);
    }

    @Test
    @DisplayName("A payment already moved by someone else (0 rows updated): nothing happens")
    void alreadyMovedPaymentIsSkipped() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(3L, ProcessorOutcome.RETURNS));
        when(held.markReleased(eq(3L), any())).thenReturn(0);

        int moved = s.processDue();

        verify(wallets, never()).credit(anyLong(), any());
        verify(tx, never()).save(any());
        verify(audit, never()).log(any(), any(), any(), anyString(), any());
        assertEquals(0, moved);
    }

    @Test
    @DisplayName("Two due payments, one of each kind: both are handled")
    void bothKindsAreHandledTogether() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(4L, ProcessorOutcome.RETURNS), due(5L, ProcessorOutcome.NOT_RETURNED));
        when(held.markReleased(eq(4L), any())).thenReturn(1);
        when(held.markNeedsReview(5L)).thenReturn(1);

        assertEquals(2, s.processDue());
    }

    @Test
    @DisplayName("Nothing is due: nothing is processed")
    void nothingDue() {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        when(held.findByStatusAndReleaseDueAtLessThanEqual(eq(HeldPaymentStatus.HOLD), any())).thenReturn(List.of());

        assertEquals(0, s.processDue());
    }
}
