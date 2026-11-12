package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import static bh.beyonmoney.cardsystem.TestIds.uid;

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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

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
import static org.mockito.Mockito.times;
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

        when(card.getId()).thenReturn(uid(11));
        when(card.getWalletId()).thenReturn(uid(22));
        when(card.getStatus()).thenReturn(status);
        when(wallet.getId()).thenReturn(uid(22));
        when(wallet.getBalance()).thenReturn(new BigDecimal("500.000"));
        when(cards.findByCardRef("CARD-1")).thenReturn(Optional.of(card));
        when(cards.findById(uid(11))).thenReturn(Optional.of(card));
        when(wallets.findById(uid(22))).thenReturn(Optional.of(wallet));
        when(wallets.charge(any(), any())).thenReturn(chargeResult);
        when(wallets.credit(any(), any())).thenReturn(1);
        when(settings.intValue("held_release_minutes", 60)).thenReturn(1);
        return new HeldPaymentService(held, tx, cards, wallets, settings, audit);
    }

    private CardTransaction original() throws Exception {
        CardTransaction t = CardTransaction.heldPurchase(uid(11), new BigDecimal("85.750"), "Noon Online", LocalDateTime.now());
        set(t, "id", uid(500));
        set(t, "txReference", "TXN-1");
        return t;
    }

    private HeldPayment due(UUID id, ProcessorOutcome outcome) {
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(id);
        when(h.getTransactionId()).thenReturn(uid(500));
        when(h.getProcessorOutcome()).thenReturn(outcome);
        return h;
    }

    private void arrangeDue(HeldPayment... items) throws Exception {
        when(held.findByStatusAndReleaseDueAtLessThanEqual(eq(HeldPaymentStatus.HOLD), any())).thenReturn(List.of(items));
        when(tx.findById(uid(500))).thenReturn(Optional.of(original()));
        when(tx.save(any())).thenAnswer(i -> {
            CardTransaction t = i.getArgument(0);
            set(t, "id", uid(777));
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
            set(t, "id", uid(600));
            return t;
        });

        s.create("CARD-1", "  Noon Online ", new BigDecimal("85.750"), ProcessorOutcome.NOT_RETURNED);

        verify(wallets).charge(uid(22), new BigDecimal("85.750"));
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
            set(t, "id", uid(600));
            return t;
        });
        LocalDateTime before = LocalDateTime.now();

        s.create("CARD-1", "Noon Online", new BigDecimal("85.750"), ProcessorOutcome.NOT_RETURNED);

        ArgumentCaptor<HeldPayment> row = ArgumentCaptor.forClass(HeldPayment.class);
        verify(held).save(row.capture());
        assertEquals(uid(600), row.getValue().getTransactionId());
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
            set(t, "id", uid(600));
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
        assertEquals(BlockRuleService.CARD_NOT_USABLE, r.message());
        verify(wallets, never()).charge(any(), any());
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
        arrangeDue(due(uid(1), ProcessorOutcome.RETURNS));
        when(held.markReleased(eq(uid(1)), any())).thenReturn(1);

        int moved = s.processDue();

        verify(wallets).credit(uid(22), new BigDecimal("85.750"));
        ArgumentCaptor<CardTransaction> refund = ArgumentCaptor.forClass(CardTransaction.class);
        verify(tx).save(refund.capture());
        assertEquals(TxType.REFUND, refund.getValue().getTxType());
        assertEquals(uid(500), refund.getValue().getRelatedTxId());
        assertEquals(TxStatus.SUCCESSFUL, refund.getValue().getStatus());
        verify(held).linkRefund(uid(1), uid(777));
        verify(tx).changeStatus(uid(500), "HOLD", "RELEASED");
        verify(audit).log(isNull(), eq(ActorRole.SYSTEM), eq(AuditAction.HELD_RELEASED), contains("TXN-1"),
                argThat(c -> uid(11).equals(c.cardId())));
        assertEquals(1, moved);
    }

    @Test
    @DisplayName("Due payment the processor did not return: NEEDS_REVIEW, no money moves, a system audit line is written")
    void notReturnedPaymentNeedsReview() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(uid(2), ProcessorOutcome.NOT_RETURNED));
        when(held.markNeedsReview(uid(2))).thenReturn(1);

        int moved = s.processDue();

        verify(wallets, never()).credit(any(), any());
        verify(tx, never()).save(any());
        verify(tx).changeStatus(uid(500), "HOLD", "NEEDS_REVIEW");
        verify(audit).log(isNull(), eq(ActorRole.SYSTEM), eq(AuditAction.HELD_NEEDS_REVIEW), contains("TXN-1"),
                argThat(c -> uid(11).equals(c.cardId())));
        assertEquals(1, moved);
    }

    @Test
    @DisplayName("A payment already moved by someone else (0 rows updated): nothing happens")
    void alreadyMovedPaymentIsSkipped() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(uid(3), ProcessorOutcome.RETURNS));
        when(held.markReleased(eq(uid(3)), any())).thenReturn(0);

        int moved = s.processDue();

        verify(wallets, never()).credit(any(), any());
        verify(tx, never()).save(any());
        verify(audit, never()).log(any(), any(), any(), anyString(), any());
        assertEquals(0, moved);
    }

    @Test
    @DisplayName("Two due payments, one of each kind: both are handled")
    void bothKindsAreHandledTogether() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(uid(4), ProcessorOutcome.RETURNS), due(uid(5), ProcessorOutcome.NOT_RETURNED));
        when(held.markReleased(eq(uid(4)), any())).thenReturn(1);
        when(held.markNeedsReview(uid(5))).thenReturn(1);

        assertEquals(2, s.processDue());
    }

    @Test
    @DisplayName("Nothing is due: nothing is processed")
    void nothingDue() {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        when(held.findByStatusAndReleaseDueAtLessThanEqual(eq(HeldPaymentStatus.HOLD), any())).thenReturn(List.of());

        assertEquals(0, s.processDue());
    }

    // ------------------------------------------------------------------ one bad payment must not stop the others

    private HeldPayment brokenDue() {
        // Its transaction does not exist, so handling it throws.
        HeldPayment h = mock(HeldPayment.class);
        when(h.getId()).thenReturn(uid(2));
        when(h.getTransactionId()).thenReturn(uid(501));
        when(h.getProcessorOutcome()).thenReturn(ProcessorOutcome.RETURNS);
        return h;
    }

    @Test
    @DisplayName("A payment with a problem is skipped and the payments before and after it are still returned")
    void oneBadPaymentDoesNotStopTheOthers() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        arrangeDue(due(uid(1), ProcessorOutcome.RETURNS), brokenDue(), due(uid(3), ProcessorOutcome.RETURNS));
        when(held.markReleased(any(), any())).thenReturn(1);

        int moved = s.processDue();

        assertEquals(2, moved);
        verify(held).linkRefund(uid(1), uid(777));
        verify(held).linkRefund(uid(3), uid(777));
    }

    @Test
    @DisplayName("Every payment runs in its own new transaction: the good ones commit, the bad one rolls back alone")
    void eachPaymentHasItsOwnTransaction() throws Exception {
        HeldPaymentService s = build(CardStatus.ACTIVE, 1);
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        s.setTransactionManager(manager);
        arrangeDue(due(uid(1), ProcessorOutcome.RETURNS), brokenDue(), due(uid(3), ProcessorOutcome.RETURNS));
        when(held.markReleased(any(), any())).thenReturn(1);

        s.processDue();

        verify(manager, times(3)).getTransaction(argThat(d ->
                d.getPropagationBehavior() == TransactionDefinition.PROPAGATION_REQUIRES_NEW));
        verify(manager, times(2)).commit(any());
        verify(manager, times(1)).rollback(any());
    }
}
