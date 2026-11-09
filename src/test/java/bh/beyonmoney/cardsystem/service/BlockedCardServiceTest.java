package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.BlockEventRepository;
import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.BlockEvent;
import bh.beyonmoney.cardsystem.staff.BlockReason;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.CardType;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * "Why was the card blocked?" for the support agent. The agent sees the category and what happened, never the rule
 * itself (its code, window or limit), and only for the agent's own chat and the customer of that chat.
 */
class BlockedCardServiceTest {

    private AuditService audit;
    private Card card;
    private ChatSession chat;
    private BlockEventRepository events;
    private CardTransactionRepository tx;

    private BlockedCardService build(CardStatus status) {
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        CardRepository cards = mock(CardRepository.class);
        CustomerRepository customers = mock(CustomerRepository.class);
        events = mock(BlockEventRepository.class);
        tx = mock(CardTransactionRepository.class);
        audit = mock(AuditService.class);

        StaffAccount agent = mock(StaffAccount.class);
        when(agent.getId()).thenReturn(uid(5));
        when(staff.findByEmail("agent@x")).thenReturn(Optional.of(agent));

        chat = mock(ChatSession.class);
        when(chat.isRecordFound()).thenReturn(true);
        when(chat.getAgentId()).thenReturn(uid(5));
        when(chat.getCustomerId()).thenReturn(uid(33));
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(chat));

        card = mock(Card.class);
        when(card.getId()).thenReturn(uid(11));
        when(card.getCustomerId()).thenReturn(uid(33));
        when(card.getStatus()).thenReturn(status);
        when(card.getLast4()).thenReturn("4821");
        when(card.getCardRef()).thenReturn("CRD-1");
        when(card.getCardType()).thenReturn(CardType.PHYSICAL);
        when(cards.findByCardRef("CRD-1")).thenReturn(Optional.of(card));

        Customer customer = mock(Customer.class);
        when(customer.getFullName()).thenReturn("Jassim Al-Mahmood");
        when(customers.findById(uid(33))).thenReturn(Optional.of(customer));
        return new BlockedCardService(chats, staff, cards, customers, events, tx, audit);
    }

    private BlockEvent event(BlockReason reason, RequestTeam team, int count, String total, int window) {
        BlockEvent e = mock(BlockEvent.class);
        when(e.getReasonCategory()).thenReturn(reason);
        when(e.getRoutedTo()).thenReturn(team);
        when(e.getAttemptCount()).thenReturn(count);
        when(e.getTotalAmount()).thenReturn(total == null ? null : new BigDecimal(total));
        when(e.getWindowMinutes()).thenReturn(window);
        when(e.getBlockedAt()).thenReturn(LocalDateTime.of(2026, 10, 6, 21, 47, 12));
        return e;
    }

    private CardTransaction withdrawal(LocalDateTime at) {
        CardTransaction t = mock(CardTransaction.class);
        when(t.getOccurredAt()).thenReturn(at);
        return t;
    }

    /** A card blocked by R2: three successful ATM withdrawals in 3 minutes, 600 BHD in total. */
    private BlockedCardView viewOfFraudBlock() {
        BlockedCardService s = build(CardStatus.BLOCKED_FRAUD);
        BlockEvent r2 = event(BlockReason.UNUSUAL_WITHDRAWAL_PATTERN, RequestTeam.FRAUD_MANAGER, 3, "600.000", 5);
        when(events.findByCardIdOrderByBlockedAtDesc(uid(11))).thenReturn(List.of(r2));
        CardTransaction w1 = withdrawal(LocalDateTime.of(2026, 10, 6, 21, 44, 12));
        CardTransaction w2 = withdrawal(LocalDateTime.of(2026, 10, 6, 21, 45, 42));
        CardTransaction w3 = withdrawal(LocalDateTime.of(2026, 10, 6, 21, 47, 12));
        when(tx.findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(eq(uid(11)), eq(TxType.ATM_WITHDRAWAL), eq(TxStatus.SUCCESSFUL), any()))
                .thenReturn(List.of(w1, w2, w3));
        return s.view("CHT-1", "agent@x", "CRD-1");
    }

    @Test
    @DisplayName("Fraud block (R2): card, holder, status and routing are shown")
    void fraudBlockShowsCardHolderStatusAndRouting() {
        BlockedCardView v = viewOfFraudBlock();

        assertEquals("•••• 4821", v.cardMasked());
        assertEquals("Physical card · Jassim Al-Mahmood", v.cardLine());
        assertEquals("Blocked · Fraud", v.statusLabel());
        assertTrue(v.fraudBlock());
        assertEquals("Fraud Team Manager (suspected fraud)", v.routedTo());
    }

    @Test
    @DisplayName("Fraud block: the agent sees the category only, the limit stays hidden")
    void fraudBlockShowsCategoryOnly() {
        BlockedCardView v = viewOfFraudBlock();

        assertEquals("Unusual withdrawal pattern", v.reason());
        assertEquals("Not shown to Customer Support", v.limit());
    }

    @Test
    @DisplayName("Fraud block: 'what happened' uses the real time span, the total and the time")
    void fraudBlockUsesTheRealTimeSpan() {
        BlockedCardView v = viewOfFraudBlock();

        assertEquals("3 ATM withdrawals in 3 minutes", v.whatHappened());
        assertEquals("600.000 BHD", v.total());
        assertEquals("Tue 6 Oct 2026 · 21:47:12", v.blockedAt());
    }

    @Test
    @DisplayName("Nothing about the rule (code or window) reaches the agent")
    void ruleDetailsNeverReachTheAgent() {
        BlockedCardView v = viewOfFraudBlock();

        assertFalse(v.toString().contains("R2"));
        assertFalse(v.toString().contains("R3"));
        assertFalse(v.whatHappened().contains("5 min"));
    }

    @Test
    @DisplayName("Viewing the block reason is written to the audit log")
    void viewingIsAudited() {
        viewOfFraudBlock();

        verify(audit).logAs(any(StaffAccount.class), eq(AuditAction.CUSTOMER_LOOKUP), contains("CHT-1"),
                argThat(c -> uid(33).equals(c.customerId()) && uid(11).equals(c.cardId())));
    }

    @Test
    @DisplayName("PIN block (R1): wrong PIN attempts, no total, handled by the Cards team")
    void pinBlockShowsWrongPinAttempts() {
        BlockedCardService s = build(CardStatus.BLOCKED_PIN);
        BlockEvent r1 = event(BlockReason.WRONG_PIN, RequestTeam.CARDS_TEAM, 3, null, 60);
        when(events.findByCardIdOrderByBlockedAtDesc(uid(11))).thenReturn(List.of(r1));

        BlockedCardView v = s.view("CHT-1", "agent@x", "CRD-1");

        assertEquals("Wrong PIN attempts", v.reason());
        assertEquals("3 wrong PIN attempts", v.whatHappened());
        assertTrue(v.total().isEmpty());
        assertEquals("Blocked · PIN", v.statusLabel());
        assertFalse(v.fraudBlock());
        assertEquals("Cards team (wrong PIN)", v.routedTo());
    }

    @Test
    @DisplayName("A card that is not blocked is refused")
    void activeCardIsRefused() {
        BlockedCardService active = build(CardStatus.ACTIVE);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> active.view("CHT-1", "agent@x", "CRD-1"));
        assertTrue(e.getMessage().contains("not blocked"));
    }

    @Test
    @DisplayName("A blocked card without a recorded block event is refused with a clear message")
    void blockedCardWithoutEventIsRefused() {
        BlockedCardService noEvent = build(CardStatus.BLOCKED_FRAUD);
        when(events.findByCardIdOrderByBlockedAtDesc(uid(11))).thenReturn(List.of());

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> noEvent.view("CHT-1", "agent@x", "CRD-1"));
        assertTrue(e.getMessage().contains("No block was recorded"));
    }

    @Test
    @DisplayName("A card of another customer is refused")
    void cardOfAnotherCustomerIsRefused() {
        BlockedCardService other = build(CardStatus.BLOCKED_FRAUD);
        when(card.getCustomerId()).thenReturn(uid(99));

        assertThrows(IllegalArgumentException.class, () -> other.view("CHT-1", "agent@x", "CRD-1"));
    }

    @Test
    @DisplayName("The chat of another agent is refused")
    void chatOfAnotherAgentIsRefused() {
        BlockedCardService foreign = build(CardStatus.BLOCKED_FRAUD);
        when(chat.getAgentId()).thenReturn(uid(6));

        assertThrows(IllegalArgumentException.class, () -> foreign.view("CHT-1", "agent@x", "CRD-1"));
    }

    @Test
    @DisplayName("An unknown chat is refused")
    void unknownChatIsRefused() {
        BlockedCardService unknown = build(CardStatus.BLOCKED_FRAUD);

        assertThrows(IllegalArgumentException.class, () -> unknown.view("CHT-X", "agent@x", "CRD-1"));
    }
}
