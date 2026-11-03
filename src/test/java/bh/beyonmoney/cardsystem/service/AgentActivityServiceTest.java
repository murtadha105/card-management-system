package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Agent activity: list, finished chats, masking and audit */
class AgentActivityServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static ChatSession chat(long id, String number, Long agentId, ChatStatus status, LocalDateTime accepted, LocalDateTime ended, String name) {
        ChatSession c = mock(ChatSession.class);
        when(c.getId()).thenReturn(id); when(c.getChatNumber()).thenReturn(number); when(c.getAgentId()).thenReturn(agentId);
        when(c.getStatus()).thenReturn(status); when(c.getAcceptedAt()).thenReturn(accepted); when(c.getEndedAt()).thenReturn(ended);
        when(c.getTypedName()).thenReturn(name); when(c.getStartedAt()).thenReturn(LocalDateTime.of(2026, 10, 9, 10, 0));
        when(c.getCustomerId()).thenReturn(77L);
        return c;
    }

    static StaffAccount agent(long id, String name, Role role) {
        StaffAccount s = mock(StaffAccount.class);
        when(s.getId()).thenReturn(id); when(s.getFullName()).thenReturn(name); when(s.getRole()).thenReturn(role);
        return s;
    }

    static ChatRating rating(long chatId, int stars) {
        ChatRating r = mock(ChatRating.class);
        when(r.getChatId()).thenReturn(chatId); when(r.getStars()).thenReturn(stars);
        return r;
    }

    static CardRequest request(long chatId, String no, LocalDateTime at) {
        CardRequest r = mock(CardRequest.class);
        when(r.getChatId()).thenReturn(chatId); when(r.getRequestNo()).thenReturn(no); when(r.getCreatedAt()).thenReturn(at);
        return r;
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Agent activity: list, finished chats, masking and audit")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        LocalDateTime t = LocalDateTime.of(2026, 10, 9, 11, 0);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        ChatRatingRepository ratings = mock(ChatRatingRepository.class);
        CardRequestRepository requests = mock(CardRequestRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        RatingsService ratingsService = mock(RatingsService.class);
        ChatMessageService messages = mock(ChatMessageService.class);
        AuditService audit = mock(AuditService.class);

        StaffAccount hussain = agent(1, "Hussain Ali", Role.SUPPORT_AGENT);
        StaffAccount ahmed = agent(2, "Ahmed Hasan", Role.SUPPORT_AGENT);
        StaffAccount cards = agent(3, "Cards Person", Role.CARDS_TEAM);
        List<StaffAccount> everyone = List.of(ahmed, cards, hussain);
        when(staff.findAll()).thenReturn(everyone);
        when(staff.findById(1L)).thenReturn(Optional.of(hussain));

        ChatSession older = chat(10, "CH-10", 1L, ChatStatus.ENDED, t, t.plusMinutes(5), "Layla Hasan");
        ChatSession newer = chat(11, "CH-11", 1L, ChatStatus.ENDED, t, t.plusHours(2), "Jassim Al-Mahmood");
        ChatSession rejected = chat(12, "CH-12", 1L, ChatStatus.ENDED, null, t.plusHours(3), "Rejected One");
        when(chats.findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(eq(ChatStatus.ENDED), any(), any()))
                .thenReturn(List.of(older, newer, rejected));
        List<ChatRating> givenRatings = List.of(rating(11, 5), rating(10, 4));
        when(ratings.findByChatIdIn(any())).thenReturn(givenRatings);
        List<CardRequest> madeRequests = List.of(request(11, "REQ-2041", t));
        when(requests.findByChatIdIn(any())).thenReturn(madeRequests);
        when(ratingsService.serviceByChat(any())).thenReturn(Map.of(10L, "General inquiry", 11L, "Unblock card"));

        AgentActivityService service = new AgentActivityService(chats, ratings, requests, staff, ratingsService, messages, audit);
        LocalDate from = LocalDate.of(2026, 10, 3), to = LocalDate.of(2026, 10, 9);

        AgentActivityService.Overview o = service.overview(from, to, null);
        check("only support agents are listed (not the Cards person)", o.agents().size() == 2);
        check("busiest agent first", o.agents().get(0).name().equals("Hussain Ali") && o.agents().get(1).name().equals("Ahmed Hasan"));
        check("a chat nobody accepted is not counted", o.agents().get(0).chats() == 2);
        check("requests of the agent's chats are counted", o.agents().get(0).requests() == 1);
        check("average rating shown with one decimal", o.agents().get(0).rating().equals("rating 4.5"));
        check("an agent with no chats shows no ratings", o.agents().get(1).chats() == 0 && o.agents().get(1).rating().equals("no ratings"));
        check("the busiest agent is selected by default", o.selectedId() == 1L && o.selectedName().equals("Hussain Ali"));
        check("chats listed newest first", o.chats().get(0).chatNumber().equals("CH-11") && o.chats().get(1).chatNumber().equals("CH-10"));
        check("chat row shows customer, topic, request and rating",
                o.chats().get(0).customer().equals("Jassim Al-Mahmood") && o.chats().get(0).topic().equals("Unblock card")
                        && o.chats().get(0).requestNos().equals("REQ-2041") && o.chats().get(0).rating().equals("rating 5 / 5"));
        check("a chat with no request says so", o.chats().get(1).requestNos().equals("no request"));

        AgentActivityService.Overview other = service.overview(from, to, 2L);
        check("choosing another agent shows that agent and no chats", other.selectedId() == 2L && other.chats().isEmpty());
        AgentActivityService.Overview unknown = service.overview(from, to, 999L);
        check("an unknown agent id falls back to the first agent", unknown.selectedId() == 1L);

        // ---- opening one chat
        when(chats.findByChatNumber("CH-11")).thenReturn(Optional.of(newer));
        when(messages.history("CH-11")).thenReturn(List.of(
                new MessageView("CUSTOMER", "Jassim", "my card is 4111 1111 1111 1111 please help", "10:01"),
                new MessageView("AGENT", "Hussain Ali", "Call 33112233, CPR 900101010 is fine", "10:02")));
        Optional<AgentActivityService.Transcript> opened = service.open("CH-11");
        check("a finished chat opens", opened.isPresent() && opened.get().agent().equals("Hussain Ali") && opened.get().topic().equals("Unblock card"));
        check("a card number inside a message is masked to its last 4 digits",
                opened.get().messages().get(0).text().equals("my card is •••• 1111 please help"));
        check("shorter numbers (phone, CPR) are not touched", opened.get().messages().get(1).text().equals("Call 33112233, CPR 900101010 is fine"));
        ArgumentCaptor<AuditContext> ctx = ArgumentCaptor.forClass(AuditContext.class);
        verify(audit).logCurrentUser(eq(AuditAction.CHAT_VIEWED), contains("CH-11"), ctx.capture());
        check("opening is written to the audit log with the chat and customer", ctx.getValue().chatId() == 11L && ctx.getValue().customerId() == 77L);

        ChatSession live = chat(20, "CH-20", 1L, ChatStatus.ACTIVE, t, null, "Live");
        ChatSession waiting = chat(21, "CH-21", null, ChatStatus.WAITING, null, null, "Waiting");
        when(chats.findByChatNumber("CH-20")).thenReturn(Optional.of(live));
        when(chats.findByChatNumber("CH-21")).thenReturn(Optional.of(waiting));
        when(chats.findByChatNumber("CH-12")).thenReturn(Optional.of(rejected));
        when(chats.findByChatNumber("CH-404")).thenReturn(Optional.empty());
        check("a chat still going cannot be opened", service.open("CH-20").isEmpty());
        check("a waiting chat cannot be opened", service.open("CH-21").isEmpty());
        check("a rejected chat cannot be opened", service.open("CH-12").isEmpty());
        check("an unknown number gives nothing", service.open("CH-404").isEmpty());
        verify(audit, times(1)).logCurrentUser(eq(AuditAction.CHAT_VIEWED), anyString(), any());
        check("refused chats are not audited as viewed", true);

        check("masking: dashes and no separators", AgentActivityService.maskCardNumbers("4111-1111-1111-1111 / 4111111111111111").equals("•••• 1111 / •••• 1111"));
        check("masking: null becomes empty text", AgentActivityService.maskCardNumbers(null).isEmpty());
        check("masking: ordinary text unchanged", AgentActivityService.maskCardNumbers("Order 12345 shipped").equals("Order 12345 shipped"));

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
