package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Ratings by topic and by employee: solved rate (thumbs up), not solved, contact, trend, low sample */
class RatingsServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }
    static String refusedWith(Runnable r) { try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    static List<ChatRating> allRatings = new ArrayList<>();
    static Map<UUID, ChatSession> chatsById = new HashMap<>();
    static List<CardRequest> allRequests = new ArrayList<>();

    static void rating(UUID chatId, boolean solved, LocalDateTime at) { rating(chatId, solved, false, at); }
    static void rating(UUID chatId, boolean solved, boolean contactOk, LocalDateTime at) {
        ChatRating r = mock(ChatRating.class);
        when(r.getChatId()).thenReturn(chatId); when(r.isSolved()).thenReturn(solved); when(r.isContactOk()).thenReturn(contactOk); when(r.getRatedAt()).thenReturn(at);
        allRatings.add(r);
    }
    static void chat(UUID id, UUID agentId) {
        ChatSession c = mock(ChatSession.class);
        when(c.getId()).thenReturn(id); when(c.getAgentId()).thenReturn(agentId); when(c.getStatus()).thenReturn(ChatStatus.ENDED);
        chatsById.put(id, c);
    }
    static void request(UUID chatId, RequestType type, RequestTeam team) {
        CardRequest r = mock(CardRequest.class);
        when(r.getChatId()).thenReturn(chatId); when(r.getRequestType()).thenReturn(type); when(r.getOwnerTeam()).thenReturn(team);
        when(r.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 10, 20, 10, 0));
        allRequests.add(r);
    }
    static StaffAccount agent(UUID id, String name, Role role) {
        StaffAccount s = mock(StaffAccount.class); when(s.getId()).thenReturn(id); when(s.getFullName()).thenReturn(name); when(s.getRole()).thenReturn(role); return s;
    }
    static LocalDateTime d(int month, int day) { return LocalDateTime.of(2026, month, day, 12, 0); }

    static RatingsService build(int endedChats) {
        ChatRatingRepository rr = mock(ChatRatingRepository.class);
        when(rr.findByRatedAtGreaterThanEqualAndRatedAtLessThan(any(), any())).thenAnswer(i -> {
            LocalDateTime from = i.getArgument(0), to = i.getArgument(1);
            return allRatings.stream().filter(r -> !r.getRatedAt().isBefore(from) && r.getRatedAt().isBefore(to)).toList(); });
        ChatSessionRepository cs = mock(ChatSessionRepository.class);
        when(cs.findByIdIn(any())).thenAnswer(i -> { Collection<UUID> ids = i.getArgument(0); return chatsById.values().stream().filter(c -> ids.contains(c.getId())).toList(); });
        List<ChatSession> ended = new ArrayList<>();
        for (int i = 0; i < endedChats; i++) { ChatSession c = mock(ChatSession.class); when(c.getAgentId()).thenReturn(i % 5 < 3 ? uid(5) : uid(6)); when(c.getAcceptedAt()).thenReturn(java.time.LocalDateTime.now()); ended.add(c); }
        when(cs.findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(eq(ChatStatus.ENDED), any(), any())).thenReturn(ended);
        CardRequestRepository rq = mock(CardRequestRepository.class);
        when(rq.findByChatIdIn(any())).thenAnswer(i -> { Collection<UUID> ids = i.getArgument(0); return allRequests.stream().filter(r -> ids.contains(r.getChatId())).toList(); });
        AuditLogRepository al = mock(AuditLogRepository.class);
        AuditLog freeze = mock(AuditLog.class); when(freeze.getChatId()).thenReturn(uid(4));
        when(al.findByActionAndChatIdIn(eq("CARD_FROZEN"), any())).thenReturn(List.of(freeze));
        StaffAccountRepository sr = mock(StaffAccountRepository.class);
        StaffAccount hussain = agent(uid(5), "Hussain Ali", Role.SUPPORT_AGENT), ahmed = agent(uid(6), "Ahmed Hasan", Role.SUPPORT_AGENT), khalid = agent(uid(9), "Khalid", Role.CARDS_TEAM);
        when(sr.findAll()).thenReturn(List.of(hussain, ahmed, khalid));
        return new RatingsService(rr, cs, rq, al, sr);
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Thumbs ratings by topic and by employee: solved rate, not solved, contact, trend, low sample")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        // current period 26 Oct to 1 Nov, previous period 19 to 25 Oct
        chat(uid(1), uid(5)); request(uid(1), RequestType.REFUND, RequestTeam.CARDS_TEAM); rating(uid(1), true, d(10, 30)); rating(uid(1), true, d(10, 31));
        chat(uid(2), uid(5)); request(uid(2), RequestType.UNBLOCK, RequestTeam.FRAUD_MANAGER); rating(uid(2), false, true, d(10, 28));
        chat(uid(3), uid(6)); request(uid(3), RequestType.CLOSE_REPLACE, RequestTeam.CARDS_TEAM); rating(uid(3), true, d(10, 27)); rating(uid(3), true, d(10, 29)); rating(uid(3), false, d(10, 30));
        chat(uid(4), uid(6)); rating(uid(4), true, d(11, 1));
        chat(uid(5), uid(5)); rating(uid(5), false, true, d(10, 31));
        chat(uid(6), uid(5)); request(uid(6), RequestType.REFUND, RequestTeam.CARDS_TEAM); rating(uid(6), true, d(10, 22));
        chat(uid(7), uid(6)); request(uid(7), RequestType.UNBLOCK, RequestTeam.CARDS_TEAM); rating(uid(7), true, d(10, 23));
        LocalDate from = LocalDate.of(2026, 10, 26), to = LocalDate.of(2026, 11, 1);

        RatingsService s = build(16);
        RatingsReport r = s.services(from, to, null, null);
        check("kpi 1: solved rate 63% (5 of 8); with fewer than 10 answers in a period the change is not shown", r.kpis().get(0).label().equals("Solved rate") && r.kpis().get(0).value().equals("63%") && r.kpis().get(0).note().equals("Too few answers to compare (10 needed in each period)"));
        check("kpi 2: 3 not solved, 38% of responses, 3 topics", r.kpis().get(1).value().equals("3") && r.kpis().get(1).note().equals("38% of responses · 3 topics"));
        check("kpi 3: 8 ratings = 50% of 16 ended chats", r.kpis().get(2).value().equals("8") && r.kpis().get(2).note().equals("50% of 16 ended chats"));
        check("kpi 4: 2 customers said not solved and agreed to be contacted", r.kpis().get(3).label().equals("To contact") && r.kpis().get(3).value().equals("2"));

        check("services table: sorted from the lowest solved rate, then by name", r.rows().size() == 5 && r.rows().get(0).name().equals("General inquiry") && r.rows().get(1).name().equals("Unblock card") && r.rows().get(4).name().equals("Refund held payment"));
        RatingsReport.Row refund = r.rows().get(4), fraudUnblock = r.rows().get(1), replace = r.rows().get(2), freeze = r.rows().get(3);
        check("refund service: 100% solved, 2 responses, no change shown because of the few answers, Successful, low sample",
                refund.solvedPercent() == 100 && refund.responses().equals("2") && refund.notSolved() == 0 && refund.change().equals("—") && refund.changeTone().equals("flat") && refund.status().equals("Successful") && refund.lowSample());
        check("unblock of a fraud block is its own topic: 0% solved, one not solved and agreed to contact, no earlier ratings so no change", fraudUnblock.name().equals("Unblock card") && fraudUnblock.solvedPercent() == 0 && fraudUnblock.notSolved() == 1 && fraudUnblock.contact() == 1 && fraudUnblock.change().equals("—") && fraudUnblock.needsReview());
        check("close and replace: 67% solved (2 of 3) and needs review", replace.solvedPercent() == 67 && replace.responses().equals("3") && replace.notSolved() == 1 && replace.contact() == 0 && replace.needsReview());
        check("a chat with a freeze and no request is an Emergency freeze", freeze.name().equals("Emergency freeze") && freeze.solvedPercent() == 100);
        check("a chat with neither is a General inquiry", r.rows().get(0).solvedPercent() == 0 && r.rows().get(0).notSolved() == 1 && r.rows().get(0).contact() == 1);
        check("focus area names the lowest topic and its share of the not solved answers", r.focusTitle().equals("Focus area · General inquiry") && r.focusText().startsWith("1 of 3 not-solved answers came from this topic."));

        check("split: 5 solved (63%) and 3 not solved (38%)", r.distribution().size() == 2 && r.distribution().get(0).solved() && r.distribution().get(0).count() == 5 && r.distribution().get(0).percent() == 63 && !r.distribution().get(1).solved() && r.distribution().get(1).count() == 3 && r.distribution().get(1).percent() == 38);
        check("trend: 6 days with ratings give 6 dots, the days before give 2 points, 7 labels on the bottom axis",
                r.trend().dots().size() == 6 && r.trend().previousLine().split(" ").length == 2 && r.trend().xTicks().size() == 7);
        check("trend: a day with 0% solved makes the axis start at 0% (6 labels up to 100%) and the 80% target line is drawn",
                r.trend().yTicks().size() == 6 && r.trend().yTicks().get(0).label().equals("0%") && r.trend().yTicks().get(5).label().equals("100%") && r.trend().showTarget());
        check("range label and number of days", r.rangeLabel().equals("Mon 26 Oct to Sun 1 Nov 2026") && r.days() == 7 && r.responses() == 8);

        RatingsReport cardsOnly = s.services(from, to, "Close and replace", null);
        check("topic filter: only Close and replace (3 ratings), and the rows carry no department", cardsOnly.rows().size() == 1 && cardsOnly.responses() == 3 && cardsOnly.rows().get(0).detail().isEmpty());
        RatingsReport oneService = s.services(from, to, "Emergency freeze", null);
        check("service filter: only that service", oneService.rows().size() == 1 && oneService.responses() == 1);
        RatingsReport solvedOnly = s.services(from, to, null, "yes");
        check("answer filter yes: five thumbs up, solved rate 100%", solvedOnly.responses() == 5 && solvedOnly.kpis().get(0).value().equals("100%"));
        RatingsReport notSolvedOnly = s.services(from, to, null, "no");
        check("answer filter no: three thumbs down, solved rate 0%, and the old 'low' link means the same", notSolvedOnly.responses() == 3 && notSolvedOnly.kpis().get(0).value().equals("0%") && s.services(from, to, null, "low").responses() == 3);

        RatingsReport e = s.employees(from, to, null, null);
        check("employees table: sorted from the highest solved rate, 75% (Ahmed) then 50% (Hussain)", e.rows().size() == 2 && e.rows().get(0).name().equals("Ahmed Hasan") && e.rows().get(0).solvedPercent() == 75 && e.rows().get(1).name().equals("Hussain Ali") && e.rows().get(1).solvedPercent() == 50);
        check("employee details: role, closed chats counted per employee, no change shown with few answers", e.rows().get(1).detail().equals("Support Agent") && e.rows().get(1).chats().equals("10") && e.rows().get(1).change().equals("—") && e.rows().get(1).changeTone().equals("flat") && e.rows().get(0).chats().equals("6"));
        check("employees: both are below the 80% target and both have a low sample (fewer than 10 ratings)", e.rows().stream().allMatch(x -> x.needsReview() && x.lowSample()));
        check("employee kpis: 2 / 2 rated, 2 below target, 2 low sample", e.kpis().get(2).value().equals("2 / 2") && e.kpis().get(3).value().equals("2") && e.kpis().get(3).note().equals("Target ≥ 80% · 2 low sample"));
        check("coaching focus is the lowest employee and warns about the small sample", e.focusTitle().equals("Coaching focus · Hussain Ali") && e.focusText().contains("is 50%") && e.focusText().contains("direction"));
        RatingsReport oneEmployee = s.employees(from, to, uid(6), null);
        check("employee filter: only Ahmed's 4 ratings", oneEmployee.rows().size() == 1 && oneEmployee.responses() == 4);

        String csv = s.csv(e);
        check("csv: a header and one line per employee, names quoted, no customer data", csv.startsWith("Name,Detail,Solved") && csv.split("\n").length == 3 && csv.contains("\"Ahmed Hasan\",\"Support Agent\",75%,4,6,1,0"));

        RatingsReport empty = s.services(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 7), null, null);
        check("a period without ratings: no rows, dashes instead of numbers, no focus, no crash", empty.rows().isEmpty() && empty.kpis().get(0).value().equals("—") && empty.focusTitle().isEmpty() && empty.trend().dots().isEmpty());

        // the answers of the managers' comment list: every answer appears, newest first
        List<RatingsService.CommentRow> list = s.comments(from, to, null, null, null);
        check("the list has every answer: 8 in all, 3 of them thumbs down", list.size() == 8 && list.stream().filter(c -> !c.solved()).count() == 3);
        check("a name or phone never appears without the permission to be contacted", list.stream().filter(c -> !c.contactOk()).allMatch(c -> c.customerName().isEmpty() && c.customerPhone().isEmpty()));
        check("the list shows who agreed to be contacted", list.stream().filter(RatingsService.CommentRow::contactOk).count() == 2);

        // the customer's rating
        ChatSessionRepository chats = mock(ChatSessionRepository.class); ChatRatingRepository ratings = mock(ChatRatingRepository.class);
        ChatRatingService rs = new ChatRatingService(chats, ratings);
        ChatSession ended = mock(ChatSession.class); when(ended.getId()).thenReturn(uid(9)); when(ended.getStatus()).thenReturn(ChatStatus.ENDED); when(ended.getAgentId()).thenReturn(uid(5)); when(ended.getAcceptedAt()).thenReturn(java.time.LocalDateTime.now());
        when(chats.findByChatNumber("CHT-1")).thenReturn(Optional.of(ended));
        check("offered after the chat ended with an agent and no rating yet", rs.canRate(ended));
        when(ratings.existsByChatId(uid(9))).thenReturn(true);
        check("not offered again once rated", !rs.canRate(ended));
        when(ratings.existsByChatId(uid(9))).thenReturn(false);
        ChatSession noAgent = mock(ChatSession.class); when(noAgent.getStatus()).thenReturn(ChatStatus.ENDED); when(noAgent.getAgentId()).thenReturn(null);
        check("not offered for a chat that ended without an agent", !rs.canRate(noAgent));
        ChatSession rejected = mock(ChatSession.class); when(rejected.getStatus()).thenReturn(ChatStatus.ENDED); when(rejected.getAgentId()).thenReturn(uid(5)); when(rejected.getAcceptedAt()).thenReturn(null);
        check("not offered for a chat the agent rejected", !rs.canRate(rejected));
        when(chats.findByChatNumber("CHT-4")).thenReturn(Optional.of(rejected));
        check("a rejected chat cannot be rated", refusedWith(() -> rs.rate("CHT-4", true, null, false)) != null);
        ChatSession active = mock(ChatSession.class); when(active.getStatus()).thenReturn(ChatStatus.ACTIVE); when(active.getAgentId()).thenReturn(uid(5));
        check("not offered while the chat is active", !rs.canRate(active));

        rs.rate("CHT-1", true, "  Very helpful  ", true);
        verify(ratings).saveAndFlush(argThat(x -> uid(9).equals(x.getChatId()) && x.isSolved() && "Very helpful".equals(x.getComment()) && !x.isContactOk()));
        check("a thumbs up is saved with the trimmed line, and the permission to be contacted is dropped", true);
        rs.rate("CHT-1", false, "The fee was not explained", true);
        verify(ratings).saveAndFlush(argThat(x -> !x.isSolved() && "The fee was not explained".equals(x.getComment()) && x.isContactOk()));
        check("a thumbs down keeps the permission to be contacted", true);
        check("a comment over 500 characters is refused", refusedWith(() -> rs.rate("CHT-1", false, "x".repeat(501), false)) != null);
        check("an unknown chat, an active chat and a chat without an agent cannot be rated", refusedWith(() -> rs.rate("CHT-X", true, null, false)) != null);
        when(chats.findByChatNumber("CHT-2")).thenReturn(Optional.of(active)); when(chats.findByChatNumber("CHT-3")).thenReturn(Optional.of(noAgent));
        check("... active", refusedWith(() -> rs.rate("CHT-2", true, null, false)) != null);
        check("... no agent", refusedWith(() -> rs.rate("CHT-3", true, null, false)) != null);
        when(ratings.existsByChatId(uid(9))).thenReturn(true);
        check("rating twice is refused", String.valueOf(refusedWith(() -> rs.rate("CHT-1", true, null, false))).contains("already rated"));
        when(ratings.existsByChatId(uid(9))).thenReturn(false);
        when(ratings.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        check("two submits at the same moment: the database rule gives the same clear answer", String.valueOf(refusedWith(() -> rs.rate("CHT-1", true, null, false))).contains("already rated"));

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
