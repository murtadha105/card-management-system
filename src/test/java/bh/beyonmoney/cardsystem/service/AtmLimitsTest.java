package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.Wallet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The ATM rules at their edges: the daily ATM limit (500 BHD) and the total daily limit (1,500 BHD), whole dinars,
 * the balance, and a card that cannot be used. Going over a limit declines the withdrawal only.
 */
class AtmLimitsTest {

    private CardRepository cards;
    private WalletRepository wallets;
    private CardTransactionRepository transactions;
    private BlockRuleService blockRules;
    private Card card;
    private Wallet wallet;
    private AtmService atm;

    @BeforeEach
    void build() {
        cards = mock(CardRepository.class);
        wallets = mock(WalletRepository.class);
        transactions = mock(CardTransactionRepository.class);
        blockRules = mock(BlockRuleService.class);
        atm = new AtmService(cards, wallets, transactions, blockRules);

        card = mock(Card.class);
        when(card.getId()).thenReturn(uid(1));
        when(card.getWalletId()).thenReturn(uid(2));
        when(card.getStatus()).thenReturn(CardStatus.ACTIVE);
        when(card.getExpiryDate()).thenReturn(LocalDate.now().plusYears(1));
        when(card.getDailyAtmLimit()).thenReturn(new BigDecimal("500.000"));
        when(card.getDailyTotalLimit()).thenReturn(new BigDecimal("1500.000"));
        when(cards.findByCardRefForUpdate("CRD-1")).thenReturn(Optional.of(card));

        wallet = mock(Wallet.class);
        when(wallet.getId()).thenReturn(uid(2));
        when(wallet.getBalance()).thenReturn(new BigDecimal("5000.000"));
        when(wallets.findById(uid(2))).thenReturn(Optional.of(wallet));
        when(wallets.charge(any(), any())).thenReturn(1);
        usedToday("0", "0");
    }

    /** What the card already withdrew at the ATM today, and what it spent in total today (cash and purchases). */
    private void usedToday(String atmAmount, String total) {
        when(transactions.sumAmountSince(any(), any(), any(), any())).thenReturn(new BigDecimal(atmAmount));
        when(transactions.sumSpentSince(any(), any())).thenReturn(new BigDecimal(total));
    }

    private AtmResult withdraw(String amount) {
        return atm.withdraw("CRD-1", new BigDecimal(amount));
    }

    @Test
    @DisplayName("500 BHD, exactly the ATM limit, is approved and the wallet is charged once")
    void exactlyTheLimitIsApproved() {
        AtmResult result = withdraw("500");

        assertTrue(result.approved());
        verify(wallets).charge(uid(2), new BigDecimal("500"));
    }

    @Test
    @DisplayName("501 BHD is declined with the amount that can still be withdrawn, and the card stays active")
    void oneOverTheLimitIsDeclined() {
        AtmResult result = withdraw("501");

        assertFalse(result.approved());
        assertFalse(result.blocked(), "a limit declines the withdrawal only, it never blocks the card");
        assertTrue(result.message().contains("up to 500 BHD"), result.message());
        verify(wallets, never()).charge(any(), any());
        verify(transactions, never()).save(any());
    }

    @Test
    @DisplayName("After 450 BHD today, 50 more is approved and 51 is declined with 'up to 50'")
    void remainingOfTheDailyAtmLimit() {
        usedToday("450", "450");

        assertTrue(withdraw("50").approved());
        AtmResult over = withdraw("51");
        assertFalse(over.approved());
        assertTrue(over.message().contains("up to 50 BHD"), over.message());
    }

    @Test
    @DisplayName("A card that already took 500 today is told the ATM limit of 500 is reached")
    void atmLimitUsedUp() {
        usedToday("500", "500");

        AtmResult result = withdraw("10");

        assertFalse(result.approved());
        assertTrue(result.message().contains("daily ATM limit of 500"), result.message());
    }

    @Test
    @DisplayName("The total daily limit counts purchases too: 1,480 spent leaves only 20 for the ATM")
    void totalDailyLimitCountsPurchases() {
        usedToday("0", "1480");

        AtmResult over = withdraw("30");
        assertFalse(over.approved());
        assertTrue(over.message().contains("up to 20 BHD"), over.message());
        assertTrue(withdraw("20").approved());
    }

    @Test
    @DisplayName("When the total for the day is used up, the message does not name an ATM figure")
    void totalLimitUsedUp() {
        usedToday("0", "1500");

        AtmResult result = withdraw("10");

        assertFalse(result.approved());
        assertTrue(result.message().contains("daily withdrawal limit for today"), result.message());
    }

    @Test
    @DisplayName("An ATM pays whole dinars only: decimals, zero and negative amounts are refused")
    void wholeDinarsOnly() {
        for (String bad : new String[]{"10.5", "0.100", "0", "-20"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> withdraw(bad), bad);
            assertEquals(AtmService.WHOLE_AMOUNT, e.getMessage());
        }
        assertTrue(withdraw("20.000").approved(), "20.000 is a whole amount");
    }

    @Test
    @DisplayName("Within the limits but above the balance: declined for balance, nothing charged")
    void notEnoughBalance() {
        when(wallet.getBalance()).thenReturn(new BigDecimal("100.000"));

        AtmResult result = withdraw("200");

        assertFalse(result.approved());
        assertEquals("Declined: not enough balance.", result.message());
        verify(wallets, never()).charge(any(), any());
    }

    @Test
    @DisplayName("If the balance changed meanwhile (the charge updates 0 rows), nothing is saved")
    void balanceChangedMeanwhile() {
        when(wallets.charge(any(), any())).thenReturn(0);

        AtmResult result = withdraw("100");

        assertFalse(result.approved());
        verify(transactions, never()).save(any());
    }

    @Test
    @DisplayName("An expired card and a frozen card cannot withdraw")
    void unusableCards() {
        when(card.getExpiryDate()).thenReturn(LocalDate.now().minusDays(1));
        assertEquals(BlockRuleService.CARD_NOT_USABLE, withdraw("10").message());

        when(card.getExpiryDate()).thenReturn(LocalDate.now().plusYears(1));
        when(card.getStatus()).thenReturn(CardStatus.FROZEN);
        AtmResult frozen = withdraw("10");
        assertFalse(frozen.approved());
        assertEquals(BlockRuleService.CARD_NOT_USABLE, frozen.message());
        verify(wallets, never()).charge(any(), any());
    }

    @Test
    @DisplayName("When R2 blocks the withdrawal (too often), it is reported as blocked and no money moves")
    void tooOftenIsBlocked() {
        when(blockRules.blockIfWithdrawingTooOften(eq(card), any(), anyString())).thenReturn("Your card has been blocked.");

        AtmResult result = withdraw("50");

        assertFalse(result.approved());
        assertTrue(result.blocked());
        verify(wallets, never()).charge(any(), any());
    }
}
