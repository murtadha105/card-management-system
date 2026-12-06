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
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.CardStatus;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestType;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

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
 * One open request per card, whatever its type. A new replacement closes an open unblock request (the customer now
 * wants a new card) and says why; an unblock is refused while a replacement is open.
 */
class OneOpenRequestPerCardTest {

    private CardRequestRepository requests;
    private RequestHistoryService history;
    private AuditService audit;
    private RequestService service;
    private Card card;
    private CardRequest otherRequest;

    @BeforeEach
    void build() {
        requests = mock(CardRequestRepository.class);
        history = mock(RequestHistoryService.class);
        audit = mock(AuditService.class);
        CardRepository cards = mock(CardRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        service = new RequestService(requests, chats, cards, staff, audit, mock(CustomerRepository.class),
                mock(WalletRepository.class), mock(CardTransactionRepository.class), mock(SettingsService.class),
                mock(CardNumberGenerator.class), history, mock(HeldPaymentRepository.class),
                mock(HeldPaymentService.class));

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
        when(card.getStatus()).thenReturn(CardStatus.BLOCKED_PIN);
        when(cards.findByCardRefForUpdate("CARD-1")).thenReturn(Optional.of(card));

        CardRequest saved = mock(CardRequest.class);
        when(saved.getId()).thenReturn(uid(7));
        when(saved.getRequestNo()).thenReturn("REQ-NEW");
        when(requests.saveAndFlush(any())).thenReturn(saved);

        otherRequest = mock(CardRequest.class);
        when(otherRequest.getId()).thenReturn(uid(8));
        when(otherRequest.getRequestNo()).thenReturn("REQ-OLD");
        when(otherRequest.getCustomerId()).thenReturn(uid(5));
        when(otherRequest.getChatId()).thenReturn(uid(4));
    }

    private void openRequestIs(RequestType type, RequestStatus status) {
        when(otherRequest.getRequestType()).thenReturn(type);
        when(otherRequest.getStatus()).thenReturn(status);
        when(requests.findByCardIdAndStatusIn(any(), any())).thenReturn(List.of(otherRequest));
        when(requests.supersede(any(), any(), any(), anyString(), any())).thenReturn(1);
    }

    @Test
    @DisplayName("A replacement closes the open unblock request of the same card and writes why")
    void replacementClosesTheOpenUnblock() {
        openRequestIs(RequestType.UNBLOCK, RequestStatus.PENDING);

        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card was lost", "LOST");

        verify(requests).supersede(eq(uid(8)), any(), eq(RequestStatus.REJECTED),
                eq(CustomerRequestTexts.DECIDED_SUPERSEDED), any());
        verify(history).record(eq(uid(8)), eq(RequestStatus.PENDING), eq(RequestStatus.REJECTED), eq(uid(1)), anyString());
        verify(audit).logAs(any(), eq(AuditAction.REQUEST_REJECTED), anyString(), any());
        verify(requests).saveAndFlush(any());
    }

    @Test
    @DisplayName("A request a colleague already opened is closed the same way")
    void openedRequestIsClosedToo() {
        openRequestIs(RequestType.UNBLOCK, RequestStatus.IN_REVIEW);

        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card was lost", "LOST");

        verify(history).record(eq(uid(8)), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.REJECTED), eq(uid(1)), anyString());
        verify(requests).saveAndFlush(any());
    }

    @Test
    @DisplayName("An unblock request is refused while a replacement is open (nothing is saved or closed)")
    void unblockIsRefusedWhileReplacementIsOpen() {
        openRequestIs(RequestType.CLOSE_REPLACE, RequestStatus.PENDING);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> service.create(
                "CHT-1", "agent@x", "CARD-1", RequestType.UNBLOCK, "The customer remembered the PIN", null));

        assertTrue(e.getMessage().contains("replacement request is already open"), e.getMessage());
        verify(requests, never()).supersede(any(), any(), any(), anyString(), any());
        verify(requests, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("A refund request on the same card is left alone")
    void refundIsNotTouched() {
        openRequestIs(RequestType.REFUND, RequestStatus.PENDING);

        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card was lost", "LOST");

        verify(requests, never()).supersede(any(), any(), any(), anyString(), any());
        verify(requests).saveAndFlush(any());
    }

    @Test
    @DisplayName("A Fraud replacement goes to the Fraud team even when the card is only PIN-blocked")
    void fraudReasonGoesToTheFraudTeam() {
        org.mockito.ArgumentCaptor<CardRequest> sent = org.mockito.ArgumentCaptor.forClass(CardRequest.class);

        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "Card used by someone else", "FRAUD");

        verify(requests).saveAndFlush(sent.capture());
        org.junit.jupiter.api.Assertions.assertEquals(bh.beyonmoney.cardsystem.staff.RequestTeam.FRAUD_MANAGER,
                sent.getValue().getOwnerTeam());
    }

    @Test
    @DisplayName("A Lost replacement of a PIN-blocked card stays with the Cards team")
    void lostReasonStaysWithTheCardsTeam() {
        org.mockito.ArgumentCaptor<CardRequest> sent = org.mockito.ArgumentCaptor.forClass(CardRequest.class);

        service.create("CHT-1", "agent@x", "CARD-1", RequestType.CLOSE_REPLACE, "The card was lost", "LOST");

        verify(requests).saveAndFlush(sent.capture());
        org.junit.jupiter.api.Assertions.assertEquals(bh.beyonmoney.cardsystem.staff.RequestTeam.CARDS_TEAM,
                sent.getValue().getOwnerTeam());
    }

    @Test
    @DisplayName("The customer reads that the request was replaced, not that it failed")
    void customerTextForAReplacedRequest() {
        String text = CustomerRequestTexts.message(RequestType.UNBLOCK, RequestStatus.REJECTED,
                CustomerRequestTexts.DECIDED_SUPERSEDED);

        assertTrue(text.contains("replaced by your newer request"), text);
    }
}
