package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.ProcessorOutcome;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The payment page (/shop): an identical payment inside the duplicate window is refused, so a double click on the
 * button can never charge the customer twice.
 */
class ShopServiceTest {

    private HeldPaymentService held;
    private CardTransactionRepository tx;
    private WalletRepository wallets;
    private SettingsService settings;

    private ShopService build(boolean duplicate, CardStatus status) {
        return build(duplicate, status, BigDecimal.ZERO);
    }

    private ShopService build(boolean duplicate, CardStatus status, BigDecimal spentToday) {
        held = mock(HeldPaymentService.class);
        tx = mock(CardTransactionRepository.class);
        wallets = mock(WalletRepository.class);
        settings = mock(SettingsService.class);
        CardRepository cards = mock(CardRepository.class);
        Card card = mock(Card.class);
        Wallet wallet = mock(Wallet.class);
        when(card.getId()).thenReturn(uid(11));
        when(card.getWalletId()).thenReturn(uid(22));
        when(card.getStatus()).thenReturn(status);
        when(wallet.getId()).thenReturn(uid(22));
        when(wallet.getBalance()).thenReturn(new BigDecimal("500.000"));
        when(card.getDailyTotalLimit()).thenReturn(new BigDecimal("1500.000"));
        when(tx.sumSpentSince(any(), any())).thenReturn(spentToday);
        when(cards.findByCardRefForUpdate("CARD-1")).thenReturn(Optional.of(card));
        when(wallets.findById(uid(22))).thenReturn(Optional.of(wallet));
        when(wallets.charge(any(), any())).thenReturn(1);
        when(settings.intValue("duplicate_payment_seconds", 45)).thenReturn(45);
        when(tx.existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(any(), any(), anyString(), any(), any())).thenReturn(duplicate);
        return new ShopService(held, cards, wallets, tx, settings);
    }

    private static final BigDecimal AMOUNT = new BigDecimal("25.000");

    @Test
    @DisplayName("The same payment twice inside the window is refused for every button: nothing charged or saved, told to wait 45 seconds")
    void duplicatePaymentIsRefusedForEveryMode() {
        for (ShopService.Mode mode : ShopService.Mode.values()) {
            ShopService s = build(true, CardStatus.ACTIVE);

            PurchaseResult r = s.pay("CARD-1", AMOUNT, mode);

            assertFalse(r.approved(), mode.toString());
            assertTrue(r.message().contains("duplicate"), mode.toString());
            assertTrue(r.message().contains("45 seconds"), mode.toString());
            verify(wallets, never()).charge(any(), any());
            verify(tx, never()).save(any());
            verify(held, never()).create(anyString(), anyString(), any(), any());
        }
    }

    @Test
    @DisplayName("The duplicate window is 'now minus the setting' (45 seconds)")
    void duplicateWindowFollowsTheSetting() {
        ShopService s = build(false, CardStatus.ACTIVE);
        LocalDateTime before = LocalDateTime.now();

        s.pay("CARD-1", AMOUNT, ShopService.Mode.SUCCESS);

        ArgumentCaptor<LocalDateTime> since = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(tx).existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(eq(uid(11)), eq(TxType.PURCHASE), eq("Noon Online"), eq(AMOUNT), since.capture());
        assertFalse(since.getValue().isBefore(before.minusSeconds(46)));
        assertTrue(since.getValue().isBefore(LocalDateTime.now().minusSeconds(44)));
    }

    @Test
    @DisplayName("Not a duplicate, success: the card is charged and the purchase is saved as SUCCESSFUL")
    void normalPurchaseIsChargedAndSaved() {
        ShopService s = build(false, CardStatus.ACTIVE);

        PurchaseResult r = s.pay("CARD-1", AMOUNT, ShopService.Mode.SUCCESS);

        ArgumentCaptor<CardTransaction> saved = ArgumentCaptor.forClass(CardTransaction.class);
        verify(tx).save(saved.capture());
        assertTrue(r.approved());
        assertEquals(TxStatus.SUCCESSFUL, saved.getValue().getStatus());
        assertEquals(TxType.PURCHASE, saved.getValue().getTxType());
    }

    @Test
    @DisplayName("A stuck payment that the processor does not return goes to the held payment service as NOT_RETURNED")
    void stuckPaymentNotReturned() {
        ShopService s = build(false, CardStatus.ACTIVE);

        s.pay("CARD-1", AMOUNT, ShopService.Mode.HELD_NOT_RETURNED);

        verify(held).create("CARD-1", "Noon Online", AMOUNT, ProcessorOutcome.NOT_RETURNED);
    }

    @Test
    @DisplayName("A stuck payment that the processor returns goes to the held payment service as RETURNS")
    void stuckPaymentReturns() {
        ShopService s = build(false, CardStatus.ACTIVE);

        s.pay("CARD-1", AMOUNT, ShopService.Mode.HELD_RETURNS);

        verify(held).create("CARD-1", "Noon Online", AMOUNT, ProcessorOutcome.RETURNS);
    }

    @Test
    @DisplayName("A blocked card is declined")
    void blockedCardIsDeclined() {
        ShopService s = build(false, CardStatus.BLOCKED_PIN);

        PurchaseResult r = s.pay("CARD-1", AMOUNT, ShopService.Mode.SUCCESS);

        assertFalse(r.approved());
        assertEquals(BlockRuleService.CARD_NOT_USABLE, r.message());
    }

    @Test
    @DisplayName("500 BHD already used today: exactly the remaining 1000 BHD can still be spent")
    void remainingDailyLimitCanBeSpent() {
        ShopService s = build(false, CardStatus.ACTIVE, new BigDecimal("500.000"));

        assertTrue(s.pay("CARD-1", new BigDecimal("1000.000"), ShopService.Mode.SUCCESS).approved());
    }

    @Test
    @DisplayName("Over the daily card limit is refused for every button: nothing charged, and the remaining amount is shown")
    void overDailyLimitIsRefusedForEveryMode() {
        for (ShopService.Mode mode : ShopService.Mode.values()) {
            ShopService s = build(false, CardStatus.ACTIVE, new BigDecimal("500.000"));

            PurchaseResult r = s.pay("CARD-1", new BigDecimal("1000.001"), mode);

            assertFalse(r.approved(), mode.toString());
            assertTrue(r.message().contains("up to 1000 BHD"), r.message());
            verify(wallets, never()).charge(any(), any());
            verify(held, never()).create(anyString(), anyString(), any(), any());
        }
    }

    @Test
    @DisplayName("The daily card limit used up: refused with the full limit in the message")
    void dailyLimitUsedUp() {
        ShopService s = build(false, CardStatus.ACTIVE, new BigDecimal("1500.000"));

        PurchaseResult r = s.pay("CARD-1", new BigDecimal("1.000"), ShopService.Mode.SUCCESS);

        assertFalse(r.approved());
        assertTrue(r.message().contains("reached your daily card limit of 1500 BHD"), r.message());
    }

    @Test
    @DisplayName("A zero amount is refused")
    void zeroAmountIsRefused() {
        ShopService s = build(false, CardStatus.ACTIVE);

        assertThrows(IllegalArgumentException.class, () -> s.pay("CARD-1", new BigDecimal("0"), ShopService.Mode.SUCCESS));
    }

    @Test
    @DisplayName("A top-up goes to the wallet even when the card is closed, and is saved as a TOP_UP transaction")
    void topUpWorksForAClosedCard() {
        ShopService s = build(false, CardStatus.CLOSED);
        when(wallets.credit(any(), any())).thenReturn(1);

        PurchaseResult r = s.topUp("CARD-1", new BigDecimal("10.000"));

        assertTrue(r.approved());
        assertEquals(new BigDecimal("510.000"), r.balanceAfter());
        verify(wallets).credit(uid(22), new BigDecimal("10.000"));
        ArgumentCaptor<CardTransaction> saved = ArgumentCaptor.forClass(CardTransaction.class);
        verify(tx).save(saved.capture());
        assertEquals(TxType.TOP_UP, saved.getValue().getTxType());
        verify(wallets, never()).charge(any(), any());
    }

    @Test
    @DisplayName("A top-up through a replaced card is refused: the old card is finished and nothing is added")
    void topUpIsRefusedForAReplacedCard() {
        ShopService s = build(false, CardStatus.REPLACED);

        assertThrows(IllegalArgumentException.class, () -> s.topUp("CARD-1", new BigDecimal("10.000")));
        verify(wallets, never()).credit(any(), any());
        verify(tx, never()).save(any());
    }

    @Test
    @DisplayName("A top-up below 0.100, above 1000 or with more than 3 decimals is refused and nothing is added")
    void topUpAmountIsChecked() {
        ShopService s = build(false, CardStatus.ACTIVE);

        for (String amount : new String[]{"0.050", "1000.001", "5.1234"}) {
            assertThrows(IllegalArgumentException.class, () -> s.topUp("CARD-1", new BigDecimal(amount)), amount);
        }
        verify(wallets, never()).credit(any(), any());
    }
}
