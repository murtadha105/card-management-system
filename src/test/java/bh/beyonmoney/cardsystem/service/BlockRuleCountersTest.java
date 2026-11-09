package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.PinAttemptRepository;
import bh.beyonmoney.cardsystem.repository.RuleSettingRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import bh.beyonmoney.cardsystem.staff.RuleSetting;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** After an employee unblocks or unfreezes a card, the PIN and withdrawal rules start counting again. */
class BlockRuleCountersTest {

    private final UUID cardId = new UUID(0L, 1L);
    private final CardRepository cards = mock(CardRepository.class);
    private final PinAttemptRepository pins = mock(PinAttemptRepository.class);
    private final CardTransactionRepository transactions = mock(CardTransactionRepository.class);
    private final RuleSettingRepository rules = mock(RuleSettingRepository.class);

    private final BlockRuleService service = new BlockRuleService(cards, pins, transactions,
            mock(BlockEventRepository.class), rules, mock(AuditService.class));

    private Card card(LocalDateTime resetAt) {
        Card card = mock(Card.class);
        when(card.getId()).thenReturn(cardId);
        when(card.getStatus()).thenReturn(CardStatus.ACTIVE);
        when(card.getCountersResetAt()).thenReturn(resetAt);
        when(cards.findByCardRefForUpdate("CRD-1")).thenReturn(Optional.of(card));
        return card;
    }

    private RuleSetting rule(RuleCode code, int limit, int window) {
        RuleSetting rule = mock(RuleSetting.class);
        when(rule.isActive()).thenReturn(true);
        when(rule.getAttemptLimit()).thenReturn(limit);
        when(rule.getWindowMinutes()).thenReturn(window);
        when(rules.findByRuleCode(code)).thenReturn(Optional.of(rule));
        return rule;
    }

    @Test
    @DisplayName("R2 counts withdrawals only from the moment the card was unfrozen")
    void withdrawalsCountFromTheReset() {
        LocalDateTime resetAt = LocalDateTime.now().minusMinutes(1);
        Card card = card(resetAt);
        rule(RuleCode.R2, 3, 5);
        when(transactions.findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(any(), any(), any(), any())).thenReturn(List.of());

        assertNull(service.blockIfWithdrawingTooOften(card, new BigDecimal("20"), "ATM"));

        verify(transactions).findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
                cardId, TxType.ATM_WITHDRAWAL, TxStatus.SUCCESSFUL, resetAt);
    }

    @Test
    @DisplayName("R1 counts wrong PINs only from the moment the card was unfrozen")
    void wrongPinsCountFromTheReset() {
        LocalDateTime resetAt = LocalDateTime.now().minusMinutes(1);
        card(resetAt);
        rule(RuleCode.R1, 3, 60);
        when(pins.findTopByCardIdAndCorrectTrueOrderByAttemptedAtDesc(cardId)).thenReturn(Optional.empty());

        PinCheckResult result = service.recordPinAttempt("CRD-1", false);

        assertTrue(result.message().contains("Incorrect PIN"));
        verify(pins).countByCardIdAndCorrectFalseAndAttemptedAtAfter(eq(cardId), eq(resetAt));
    }
}
