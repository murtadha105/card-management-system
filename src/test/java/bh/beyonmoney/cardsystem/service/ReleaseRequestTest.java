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
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Release: a request a colleague opened and left goes back to the team, but only after the waiting time, with a
 * written reason, and never by the colleague who holds it.
 */
class ReleaseRequestTest {

    private CardRequestRepository requests;
    private RequestHistoryService history;
    private AuditService audit;
    private RequestService service;
    private CardRequest request;

    @BeforeEach
    void build() {
        requests = mock(CardRequestRepository.class);
        history = mock(RequestHistoryService.class);
        audit = mock(AuditService.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        SettingsService settings = mock(SettingsService.class);
        when(settings.intValue("release_after_minutes", 60)).thenReturn(60);
        service = new RequestService(requests, mock(ChatSessionRepository.class), mock(CardRepository.class), staff,
                audit, mock(CustomerRepository.class), mock(WalletRepository.class),
                mock(CardTransactionRepository.class), settings, mock(CardNumberGenerator.class), history,
                mock(HeldPaymentRepository.class), mock(HeldPaymentService.class));

        StaffAccount mohd = mock(StaffAccount.class);
        when(mohd.getId()).thenReturn(uid(2));
        when(staff.findByEmail("mohd@x")).thenReturn(Optional.of(mohd));
        StaffAccount khalid = mock(StaffAccount.class);
        when(khalid.getId()).thenReturn(uid(1));
        when(khalid.getFullName()).thenReturn("Khalid");
        when(staff.findByEmail("khalid@x")).thenReturn(Optional.of(khalid));
        when(staff.findById(uid(1))).thenReturn(Optional.of(khalid));

        // Khalid opened the request and holds it.
        request = mock(CardRequest.class);
        when(request.getId()).thenReturn(uid(7));
        when(request.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(request.getStatus()).thenReturn(RequestStatus.IN_REVIEW);
        when(request.getDecidedBy()).thenReturn(uid(1));
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(request));
        when(requests.release(any(), any(), any(), any(), any())).thenReturn(1);
    }

    @Test
    @DisplayName("Before the waiting time the request stays with the colleague")
    void tooEarlyIsRefused() {
        when(history.lastOpenedAt(uid(7))).thenReturn(LocalDateTime.now().minusMinutes(10));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.release("REQ-1", RequestTeam.CARDS_TEAM, "mohd@x", "Khalid is on leave"));

        assertTrue(e.getMessage().contains("less than 60 minutes"), e.getMessage());
        verify(requests, never()).release(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("After the waiting time it goes back to the team, with both names in the history and the audit log")
    void releasedAfterTheWaitingTime() {
        when(history.lastOpenedAt(uid(7))).thenReturn(LocalDateTime.now().minusMinutes(61));

        service.release("REQ-1", RequestTeam.CARDS_TEAM, "mohd@x", "Khalid is on leave");

        verify(requests).release(uid(7), RequestTeam.CARDS_TEAM, uid(1), RequestStatus.IN_REVIEW, RequestStatus.PENDING);
        verify(history).record(eq(uid(7)), eq(RequestStatus.IN_REVIEW), eq(RequestStatus.PENDING), eq(uid(2)),
                contains("Released from Khalid"));
        verify(audit).logAs(any(), eq(AuditAction.REQUEST_RELEASED), contains("Khalid is on leave"), any());
    }

    @Test
    @DisplayName("The colleague who holds the request cannot release it, and a reason is required")
    void ownRequestAndMissingReasonAreRefused() {
        when(history.lastOpenedAt(uid(7))).thenReturn(LocalDateTime.now().minusMinutes(61));

        assertThrows(IllegalArgumentException.class,
                () -> service.release("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x", "I want to release it"));
        assertThrows(IllegalArgumentException.class,
                () -> service.release("REQ-1", RequestTeam.CARDS_TEAM, "mohd@x", "no"));
        verify(requests, never()).release(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("A request the colleague decided a moment earlier is not released")
    void decidedMeanwhileIsRefused() {
        when(history.lastOpenedAt(uid(7))).thenReturn(LocalDateTime.now().minusMinutes(61));
        when(requests.release(any(), any(), any(), any(), any())).thenReturn(0);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.release("REQ-1", RequestTeam.CARDS_TEAM, "mohd@x", "Khalid is on leave"));

        assertTrue(e.getMessage().contains("changed meanwhile"), e.getMessage());
        verify(history, never()).record(any(), any(), any(), any(), any());
    }
}
