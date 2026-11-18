package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Every waiting chat is treated the same: the agent may reject it, whether or not a customer record was found */
class ChatRejectTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    @Test
    void everythingHolds() {
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        AuditService audit = mock(AuditService.class);
        StaffAccount agent = mock(StaffAccount.class);
        when(agent.getId()).thenReturn(uid(1));
        when(staff.findByEmail("a@x.com")).thenReturn(Optional.of(agent));
        ChatService service = new ChatService(chats, mock(CustomerRepository.class), audit, staff, mock(ChatAccess.class));

        for (boolean known : new boolean[]{false, true}) {
            ChatSession chat = mock(ChatSession.class);
            String number = known ? "CHT-KNOWN" : "CHT-UNKNOWN";
            when(chat.getId()).thenReturn(uid(known ? 2 : 3)); when(chat.isRecordFound()).thenReturn(known);
            when(chats.findByChatNumber(number)).thenReturn(Optional.of(chat));
            when(chats.reject(eq(chat.getId()), eq(uid(1)), eq(ChatStatus.WAITING), eq(ChatStatus.ENDED), any())).thenReturn(1);
            check("a waiting chat can be rejected when a record " + (known ? "was" : "was not") + " found", service.reject(number, "a@x.com"));
            check("the answer for the customer says who it is for", service.hasRecord(number) == known);
        }
        verify(audit, org.mockito.Mockito.times(2)).logAs(eq(agent), eq(AuditAction.CHAT_REJECTED), org.mockito.ArgumentMatchers.anyString(), any());

        ChatSession gone = mock(ChatSession.class);
        when(gone.getId()).thenReturn(uid(4));
        when(chats.findByChatNumber("CHT-TAKEN")).thenReturn(Optional.of(gone));
        when(chats.reject(eq(uid(4)), any(), any(), any(), any())).thenReturn(0);
        check("a chat that is no longer waiting cannot be rejected", !service.reject("CHT-TAKEN", "a@x.com"));
        check("an unknown chat cannot be rejected", !service.reject("CHT-NOPE", "a@x.com"));

        check("the customer message for a missing record points to a branch", ChatService.rejectionMessage(false).contains("customer record"));
        check("the customer message for a known customer does not say the record is missing",
                !ChatService.rejectionMessage(true).contains("record") && ChatService.rejectionMessage(true).length() > 20);
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
