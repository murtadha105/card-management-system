package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.PinAttemptRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.BlockEvent;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The two automatic block rules at their edges.
 * R1: the 3rd wrong PIN in the window blocks the card and sends it to the Cards team.
 * R2: when 3 withdrawals were already made in the window, the 4th is refused, the card is blocked and the case goes
 * to the Fraud manager.
 */
class BlockRulesR1R2Test {

    private CardRepository cards;
    private PinAttemptRepository pins;
    private CardTransactionRepository transactions;
    private BlockEventRepository events;
    private RuleSettingRepository rules;
    private AuditService audit;
    private BlockRuleService service;
    private Card card;
    private RuleSetting r1;
    private RuleSetting r2;

    @BeforeEach
    void build() {
        cards = mock(CardRepository.class);
        pins = mock(PinAttemptRepository.class);
        transactions = mock(CardTransactionRepository.class);
        events = mock(BlockEventRepository.class);
        rules = mock(RuleSettingRepository.class);
        audit = mock(AuditService.class);
        service = new BlockRuleService(cards, pins, transactions, events, rules, audit);

        card = mock(Card.class);
        when(card.getId()).thenReturn(uid(1));
        when(card.getCardRef()).thenReturn("CRD-1");
        when(card.getCustomerId()).thenReturn(uid(3));
        when(card.getStatus()).thenReturn(CardStatus.ACTIVE);
        when(card.getExpiryDate()).thenReturn(LocalDate.now().plusYears(1));
        when(cards.findByCardRefForUpdate("CRD-1")).thenReturn(Optional.of(card));
        when(cards.changeStatus(any(), anyString(), anyString())).thenReturn(1);

        r1 = rule(RuleCode.R1, 3, 60);
        r2 = rule(RuleCode.R2, 3, 5);
        when(pins.findTopByCardIdAndCorrectTrueOrderByAttemptedAtDesc(any())).thenReturn(Optional.empty());
        when(transactions.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private RuleSetting rule(RuleCode code, int limit, int window) {
        RuleSetting rule = mock(RuleSetting.class);
        when(rule.isActive()).thenReturn(true);
        when(rule.getAttemptLimit()).thenReturn(limit);
        when(rule.getWindowMinutes()).thenReturn(window);
        when(rules.findByRuleCode(code)).thenReturn(Optional.of(rule));
        return rule;
    }

    private void wrongPinsInWindow(int count) {
        when(pins.countByCardIdAndCorrectFalseAndAttemptedAtAfter(any(), any())).thenReturn((long) count);
    }

    private void withdrawalsInWindow(int count) {
        when(transactions.findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(any(), any(), any(), any()))
                .thenReturn(Collections.nCopies(count,
                        new CardTransaction(uid(1), TxType.ATM_WITHDRAWAL, new BigDecimal("100"), "ATM", "T1",
                                LocalDateTime.now())));
    }

    // ------------------------------------------------------------------ R1: wrong PINs

    @Test
    @DisplayName("R1: the 1st and the 2nd wrong PIN do not block, and the customer is not told how many are left")
    void firstTwoWrongPinsDoNotBlock() {
        wrongPinsInWindow(1);
        PinCheckResult first = service.recordPinAttempt("CRD-1", false);
        wrongPinsInWindow(2);
        PinCheckResult second = service.recordPinAttempt("CRD-1", false);

        assertFalse(first.blocked());
        assertFalse(second.blocked());
        assertEquals("Incorrect PIN.", second.message());
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("R1: the 3rd wrong PIN blocks the card to BLOCKED_PIN for the Cards team, with an event and an audit line")
    void thirdWrongPinBlocks() {
        wrongPinsInWindow(3);

        PinCheckResult result = service.recordPinAttempt("CRD-1", false);

        assertTrue(result.blocked());
        verify(cards).changeStatus(uid(1), "ACTIVE", "BLOCKED_PIN");
        ArgumentCaptor<BlockEvent> event = ArgumentCaptor.forClass(BlockEvent.class);
        verify(events).save(event.capture());
        assertEquals(RuleCode.R1, event.getValue().getRuleCode());
        assertEquals(RequestTeam.CARDS_TEAM, event.getValue().getRoutedTo());
        verify(audit).log(isNull(), eq(ActorRole.SYSTEM), eq(AuditAction.CARD_BLOCKED_AUTO),
                contains("Rule R1"), any());
    }

    @Test
    @DisplayName("R1: a correct PIN is accepted, counts nothing and blocks nothing")
    void correctPinNeverBlocks() {
        PinCheckResult result = service.recordPinAttempt("CRD-1", true);

        assertFalse(result.blocked());
        assertEquals("PIN accepted.", result.message());
        verify(pins, never()).countByCardIdAndCorrectFalseAndAttemptedAtAfter(any(), any());
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("R1 switched off by the admin: even 5 wrong PINs do not block")
    void r1SwitchedOff() {
        when(r1.isActive()).thenReturn(false);
        wrongPinsInWindow(5);

        assertFalse(service.recordPinAttempt("CRD-1", false).blocked());
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("R1: a card that cannot be used is not counted at all")
    void inactiveCardIsNotCounted() {
        when(card.getStatus()).thenReturn(CardStatus.BLOCKED_PIN);

        PinCheckResult result = service.recordPinAttempt("CRD-1", false);

        assertFalse(result.counted());
        assertEquals(BlockRuleService.CARD_NOT_USABLE, result.message());
        verify(pins, never()).save(any());
    }

    @Test
    @DisplayName("R1: when two wrong PINs arrive together, only one blocks the card (the status change updates 0 rows the second time)")
    void onlyOneBlockEvent() {
        wrongPinsInWindow(3);
        when(cards.changeStatus(any(), anyString(), anyString())).thenReturn(0);

        PinCheckResult result = service.recordPinAttempt("CRD-1", false);

        assertFalse(result.blocked());
        verify(events, never()).save(any());
    }

    // ------------------------------------------------------------------ R2: too many withdrawals

    @Test
    @DisplayName("R2: with 2 withdrawals already made, the 3rd is allowed")
    void thirdWithdrawalIsAllowed() {
        withdrawalsInWindow(2);

        assertNull(service.blockIfWithdrawingTooOften(card, new BigDecimal("100"), "ATM-1"));
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("R2: with 3 withdrawals already made, the 4th is refused and the card goes to BLOCKED_FRAUD for the Fraud manager")
    void fourthWithdrawalBlocks() {
        withdrawalsInWindow(3);

        String message = service.blockIfWithdrawingTooOften(card, new BigDecimal("100"), "ATM-1");

        assertEquals("Your card has been blocked. Please contact customer support.", message);
        verify(cards).changeStatus(uid(1), "ACTIVE", "BLOCKED_FRAUD");
        ArgumentCaptor<BlockEvent> event = ArgumentCaptor.forClass(BlockEvent.class);
        verify(events).save(event.capture());
        assertEquals(RuleCode.R2, event.getValue().getRuleCode());
        assertEquals(RequestTeam.FRAUD_MANAGER, event.getValue().getRoutedTo());
        // the refused attempt is saved as a declined withdrawal, so the Fraud manager can see it
        ArgumentCaptor<CardTransaction> attempt = ArgumentCaptor.forClass(CardTransaction.class);
        verify(transactions).save(attempt.capture());
        assertEquals(new BigDecimal("100"), attempt.getValue().getAmount());
    }

    @Test
    @DisplayName("R2 switched off by the admin: any number of withdrawals is allowed")
    void r2SwitchedOff() {
        when(r2.isActive()).thenReturn(false);
        withdrawalsInWindow(9);

        assertNull(service.blockIfWithdrawingTooOften(card, new BigDecimal("100"), "ATM-1"));
        verify(cards, never()).changeStatus(any(), anyString(), anyString());
    }
}
