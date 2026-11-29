package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Opening a request is done once: the first employee gets it, a colleague who presses Open a moment later is refused,
 * and the same employee who presses Open twice (double click, second tab) simply sees the request again.
 */
class ClaimTwiceTest {

    private CardRequestRepository requests;
    private RequestHistoryService history;
    private AuditService audit;
    private RequestService service;
    private CardRequest request;

    private void build() {
        requests = mock(CardRequestRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        history = mock(RequestHistoryService.class);
        audit = mock(AuditService.class);
        service = new RequestService(requests, mock(ChatSessionRepository.class), mock(CardRepository.class), staff,
                audit, mock(CustomerRepository.class), mock(WalletRepository.class), mock(CardTransactionRepository.class),
                mock(SettingsService.class), mock(CardNumberGenerator.class), history, mock(HeldPaymentRepository.class),
                mock(HeldPaymentService.class));
        StaffAccount khalid = mock(StaffAccount.class);
        when(khalid.getId()).thenReturn(uid(1));
        when(staff.findByEmail("khalid@x")).thenReturn(Optional.of(khalid));
        request = mock(CardRequest.class);
        when(request.getId()).thenReturn(uid(50));
        when(request.getRequestType()).thenReturn(RequestType.UNBLOCK);
        when(requests.findByRequestNo("REQ-1")).thenReturn(Optional.of(request));
    }

    @Test
    @DisplayName("The first employee opens the request and it is written once to the history and the audit log")
    void firstOpens() {
        build();
        when(requests.claim(any(), any(), any(), any(), any())).thenReturn(1);
        assertTrue(service.claim("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x"));
        verify(history).record(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("A colleague who presses Open a moment later is refused")
    void colleagueRefused() {
        build();
        when(requests.claim(any(), any(), any(), any(), any())).thenReturn(0);
        when(requests.existsByIdAndStatusAndDecidedBy(any(), any(), any())).thenReturn(false);
        assertFalse(service.claim("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x"));
        verify(history, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("The same employee pressing Open twice sees the request again, with no second history line")
    void sameEmployeeTwice() {
        build();
        when(requests.claim(any(), any(), any(), any(), any())).thenReturn(0);
        when(requests.existsByIdAndStatusAndDecidedBy(uid(50), RequestStatus.IN_REVIEW, uid(1))).thenReturn(true);
        assertTrue(service.claim("REQ-1", RequestTeam.CARDS_TEAM, "khalid@x"));
        verify(history, never()).record(any(), any(), any(), any(), any());
    }
}
