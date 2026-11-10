package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomerRequestTextsTest {

    @Test
    @DisplayName("An unblock request executed as close only tells the customer the card is closed")
    void messageFollowsTheDecision() {
        assertEquals("Your card is closed. No new card was issued.", CustomerRequestTexts.message(
                RequestType.UNBLOCK, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_CLOSE_ONLY));
        assertEquals("Your card is closed. No new card was issued.", CustomerRequestTexts.message(
                RequestType.CLOSE_REPLACE, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_CLOSE_ONLY));
        assertEquals("Your card is active again.", CustomerRequestTexts.message(
                RequestType.CLOSE_REPLACE, RequestStatus.EXECUTED, CustomerRequestTexts.DECIDED_UNBLOCK));
    }

    private Card card(CardStatus status, LocalDate expiry) {
        Card card = mock(Card.class);
        when(card.getStatus()).thenReturn(status);
        when(card.getExpiryDate()).thenReturn(expiry);
        return card;
    }

    @Test
    @DisplayName("A card works through its expiry day and not after it")
    void expiredCardCannotBeUsed() {
        LocalDate today = LocalDate.now();
        assertFalse(BlockRuleService.cannotBeUsed(card(CardStatus.ACTIVE, today)));
        assertTrue(BlockRuleService.cannotBeUsed(card(CardStatus.ACTIVE, today.minusDays(1))));
        assertTrue(BlockRuleService.cannotBeUsed(card(CardStatus.FROZEN, today.plusDays(1))));
    }
}
