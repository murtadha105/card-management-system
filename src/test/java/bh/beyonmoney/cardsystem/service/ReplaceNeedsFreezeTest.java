package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CardTransactionRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.HeldPaymentRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.repository.WalletRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.RequestType;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A card is replaced only after it was frozen or blocked: an active card could still be used (and later blocked
 * by a rule) while the replacement request waits.
 */
class ReplaceNeedsFreezeTest {

    private CardRequestRepository requests;
    private CardRepository cards;
    private RequestService service;
    private Card card;

    @BeforeEach
    void build() {
        requests = mock(CardRequestRepository.class);
        cards = mock(CardRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        service = new RequestService(requests, chats, cards, staff,
                mock(AuditService.class), mock(CustomerRepository.class), mock(WalletRepository.class),
                mock(CardTransactionRepository.class), mock(SettingsService.class), mock(CardNumberGenerator.class),
                mock(RequestHistoryService.class), mock(HeldPaymentRepository.class), mock(HeldPaymentService.class));

        StaffAccount agent = mock(StaffAccount.class);
        when(agent.getId()).thenReturn(uid(1));
        when(staff.findByEmail("agent@x")).thenReturn(Optional.of(agent));

        ChatSession chat = mock(ChatSession.class);
        when(chat.getStatus()).thenReturn(ChatStatus.ACTIVE);
        when(chat.isRecordFound()).thenReturn(true);
        when(chat.getAgentId()).thenReturn(uid(1));
        when(chat.getCustomerId()).thenReturn(uid(5));
        when(chat.getId()).thenReturn(uid(6));
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(chat));

        card = mock(Card.class);
        when(card.getId()).thenReturn(uid(9));
        when(card.getCustomerId()).thenReturn(uid(5));
        when(card.getCardRef()).thenReturn("CARD-1");
        when(cards.findByCardRefForUpdate("CARD-1")).thenReturn(Optional.of(card));

        CardRequest saved = mock(CardRequest.class);
        when(saved.getId()).thenReturn(uid(7));
        when(saved.getRequestNo()).thenReturn("REQ-1");
        when(requests.saveAndFlush(any())).thenReturn(saved);
    }

    @Test
    @DisplayName("An active card cannot be sent for replacement until it is frozen")
    void activeCardIsRefused() {
        when(card.getStatus()).thenReturn(CardStatus.ACTIVE);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.create(
                "CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card is damaged", "DAMAGED"));

        assertTrue(e.getMessage().contains("Freeze the card first"), e.getMessage());
        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("A frozen or blocked card can be sent for replacement")
    void frozenOrBlockedCardIsAccepted() {
        when(card.getStatus()).thenReturn(CardStatus.FROZEN);
        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card is damaged", "DAMAGED");

        when(card.getStatus()).thenReturn(CardStatus.BLOCKED_PIN);
        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "Lost after the PIN block", "LOST");

        verify(requests, org.mockito.Mockito.times(2)).saveAndFlush(any());
    }
}
