package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A chat that waited too long without an agent is closed by the system, so the queue shows only real customers. */
class ChatExpiryTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 16, 12, 0);

    private ChatSessionRepository chats;
    private AuditService audit;
    private ChatService service;

    @BeforeEach
    void build() {
        chats = mock(ChatSessionRepository.class);
        audit = mock(AuditService.class);
        service = new ChatService(chats, mock(CustomerRepository.class), audit,
                mock(StaffAccountRepository.class), new ChatAccess());
    }

    private ChatSession waiting(int n) {
        ChatSession chat = mock(ChatSession.class);
        when(chat.getId()).thenReturn(uid(n));
        when(chat.getChatNumber()).thenReturn("CHT-" + n);
        return chat;
    }

    @Test
    @DisplayName("Chats waiting longer than the limit are closed and audited")
    void oldWaitingChatsAreClosed() {
        ChatSession a = waiting(1);
        ChatSession b = waiting(2);
        when(chats.findByStatusAndStartedAtBefore(ChatStatus.WAITING, NOW.minusMinutes(ChatService.WAITING_LIMIT_MINUTES)))
                .thenReturn(List.of(a, b));
        when(chats.cancel(any(), eq(ChatStatus.WAITING), eq(ChatStatus.ENDED), eq(NOW))).thenReturn(1);

        assertEquals(List.of("CHT-1", "CHT-2"), service.expireWaiting(NOW, number -> false));

        verify(audit, times(2)).log(any(), any(), eq(AuditAction.CHAT_ENDED), contains("closed automatically"), any());
    }

    @Test
    @DisplayName("A chat an agent accepted a moment earlier is left alone")
    void acceptedMeanwhileIsLeftAlone() {
        ChatSession a = waiting(1);
        when(chats.findByStatusAndStartedAtBefore(any(), any())).thenReturn(List.of(a));
        when(chats.cancel(any(), any(), any(), any())).thenReturn(0);

        assertEquals(List.of(), service.expireWaiting(NOW, number -> false));

        verify(audit, never()).log(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("A customer who is still waiting on the page is never closed, however long the wait")
    void customerStillWaitingIsNeverClosed() {
        ChatSession present = waiting(1);
        ChatSession gone = waiting(2);
        when(chats.findByStatusAndStartedAtBefore(any(), any())).thenReturn(List.of(present, gone));
        when(chats.cancel(any(), any(), any(), any())).thenReturn(1);

        List<String> closed = service.expireWaiting(NOW, number -> number.equals("CHT-1"));

        assertEquals(List.of("CHT-2"), closed);
        verify(chats, never()).cancel(eq(uid(1)), any(), any(), any());
    }
}
