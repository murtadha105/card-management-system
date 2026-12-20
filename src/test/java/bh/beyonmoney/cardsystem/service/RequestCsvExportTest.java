package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The CSV export of the request list (FR17). */
class RequestCsvExportTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 2, 12, 0);

    @Test
    @DisplayName("The CSV lists each request with its status and times, oldest first")
    void listsRequestsWithTheirTimes() {
        CardRequest done = request(1, "REQ-DONE", RequestStatus.EXECUTED, NOW.minusHours(5), NOW.minusHours(3));
        CardRequest waiting = request(2, "REQ-WAITING", RequestStatus.PENDING, NOW.minusHours(1), null);
        CardRequestRepository requests = mock(CardRequestRepository.class);
        when(requests.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(waiting, done));

        RequestStatusHistory opened = mock(RequestStatusHistory.class);
        when(opened.getRequestId()).thenReturn(uid(1));
        when(opened.getChangedAt()).thenReturn(NOW.minusHours(4));
        RequestStatusHistoryRepository history = mock(RequestStatusHistoryRepository.class);
        when(history.findByRequestIdInAndNewStatus(any(), eq(RequestStatus.IN_REVIEW))).thenReturn(List.of(opened));

        OperationsService service = new OperationsService(requests, history, null, null, null, null, null, null);

        assertEquals("Request,Type,Team,Status,Created,Response (minutes),Resolution (minutes)\r\n"
                        + "REQ-DONE,UNBLOCK,CARDS_TEAM,EXECUTED,2026-11-02 07:00,60,120\r\n"
                        + "REQ-WAITING,UNBLOCK,CARDS_TEAM,PENDING,2026-11-02 11:00,,\r\n",
                service.requestsCsv(OperationsPeriod.WEEK, NOW));
    }

    private static CardRequest request(int id, String number, RequestStatus status, LocalDateTime created,
                                       LocalDateTime decided) {
        CardRequest request = mock(CardRequest.class);
        when(request.getId()).thenReturn(uid(id));
        when(request.getRequestNo()).thenReturn(number);
        when(request.getRequestType()).thenReturn(RequestType.UNBLOCK);
        when(request.getOwnerTeam()).thenReturn(RequestTeam.CARDS_TEAM);
        when(request.getStatus()).thenReturn(status);
        when(request.getCreatedAt()).thenReturn(created);
        when(request.getDecidedAt()).thenReturn(decided);
        return request;
    }
}
