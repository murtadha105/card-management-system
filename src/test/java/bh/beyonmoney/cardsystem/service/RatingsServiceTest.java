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

/** Ratings by topic and by employee: averages, CSAT, trend, low sample */
class RatingsServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }
    static String refusedWith(Runnable r) { try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    static List<ChatRating> allRatings = new ArrayList<>();
    static Map<UUID, ChatSession> chatsById = new HashMap<>();
    static List<CardRequest> allRequests = new ArrayList<>();

    static void rating(UUID chatId, int stars, LocalDateTime at) {
        ChatRating r = mock(ChatRating.class);
        when(r.getChatId()).thenReturn(chatId); when(r.getStars()).thenReturn(stars); when(r.getRatedAt()).thenReturn(at);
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
    @org.junit.jupiter.api.DisplayName("Ratings by topic and by employee: averages, CSAT, trend, low sample")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        // current period 26 Oct to 1 Nov, previous period 19 to 25 Oct
        chat(uid(1), uid(5)); request(uid(1), RequestType.REFUND, RequestTeam.CARDS_TEAM); rating(uid(1), 5, d(10, 30)); rating(uid(1), 4, d(10, 31));
        chat(uid(2), uid(5)); request(uid(2), RequestType.UNBLOCK, RequestTeam.FRAUD_MANAGER); rating(uid(2), 2, d(10, 28));
        chat(uid(3), uid(6)); request(uid(3), RequestType.CLOSE_REPLACE, RequestTeam.CARDS_TEAM); rating(uid(3), 5, d(10, 27)); rating(uid(3), 5, d(10, 29)); rating(uid(3), 3, d(10, 30));
        chat(uid(4), uid(6)); rating(uid(4), 4, d(11, 1));
        chat(uid(5), uid(5)); rating(uid(5), 1, d(10, 31));
        chat(uid(6), uid(5)); request(uid(6), RequestType.REFUND, RequestTeam.CARDS_TEAM); rating(uid(6), 4, d(10, 22));
        chat(uid(7), uid(6)); request(uid(7), RequestType.UNBLOCK, RequestTeam.CARDS_TEAM); rating(uid(7), 5, d(10, 23));
        LocalDate from = LocalDate.of(2026, 10, 26), to = LocalDate.of(2026, 11, 1);

        RatingsService s = build(16);
        RatingsReport r = s.services(from, to, null, null);
        check("kpi 1: average 3.6 / 5 (29 stars over 8), change -0.9 against the previous 7 days", r.kpis().get(0).value().equals("3.6 / 5") && r.kpis().get(0).note().equals("−0.9 vs previous 7 days"));
        check("kpi 2: satisfied 63% (5 of 8), 37 points down", r.kpis().get(1).value().equals("63%") && r.kpis().get(1).note().equals("5 of 8 responses · -37 pp"));
        check("kpi 3: 8 ratings = 50% of 16 ended chats", r.kpis().get(2).value().equals("8") && r.kpis().get(2).note().equals("50% of 16 ended chats"));
        check("kpi 4: 2 low ratings, 25% of responses, 2 topics", r.kpis().get(3).value().equals("2") && r.kpis().get(3).note().equals("25% of responses · 2 topics"));

        check("services table: sorted from the lowest average", r.rows().size() == 5 && r.rows().get(0).name().equals("General inquiry") && r.rows().get(4).name().equals("Refund held payment"));
        RatingsReport.Row refund = r.rows().get(4), fraudUnblock = r.rows().get(1), replace = r.rows().get(3), freeze = r.rows().get(2);
        check("refund service: 4.5, 2 responses, CSAT 100%, up 0.5, Successful (4.5 meets the target), low sample",
                refund.average().equals("4.5") && refund.responses().equals("2") && refund.csat().equals("100%") && refund.change().equals("+0.5") && refund.changeTone().equals("up") && refund.status().equals("Successful") && refund.lowSample());
        check("unblock of a fraud block is its own topic, 2.0, one low rating, no earlier ratings so no change", fraudUnblock.name().equals("Unblock card") && fraudUnblock.average().equals("2.0") && fraudUnblock.low() == 1 && fraudUnblock.change().equals("—") && fraudUnblock.needsReview());
        check("close and replace: 4.3 from 5, 5, 3 and needs review", replace.average().equals("4.3") && replace.responses().equals("3") && replace.needsReview());
        check("a chat with a freeze and no request is an Emergency freeze", freeze.name().equals("Emergency freeze") && freeze.average().equals("4.0"));
        check("a chat with neither is a General inquiry", r.rows().get(0).average().equals("1.0") && r.rows().get(0).low() == 1);
        check("focus area names the lowest topic and its share of the low ratings", r.focusTitle().equals("Focus area · General inquiry") && r.focusText().startsWith("1 of 2 low ratings came from this topic."));

        check("distribution: 5 stars 3 (38%), 4 stars 2 (25%), 3 stars 1, 2 stars 1, 1 star 1", r.distribution().get(0).count() == 3 && r.distribution().get(0).percent() == 38 && r.distribution().get(1).count() == 2 && r.distribution().get(1).percent() == 25 && r.distribution().get(4).stars() == 1 && r.distribution().get(4).count() == 1);
        check("trend: 6 days with ratings give 6 dots, the days before give 2 points, 7 labels on the bottom axis",
                r.trend().dots().size() == 6 && r.trend().previousLine().split(" ").length == 2 && r.trend().xTicks().size() == 7);
        check("trend: the lowest daily average is 2.0, so the axis starts at 2.0 (7 labels up to 5.0) and the target line is drawn",
                r.trend().yTicks().size() == 7 && r.trend().yTicks().get(0).label().equals("2.0") && r.trend().showTarget());
        check("range label and number of days", r.rangeLabel().equals("Mon 26 Oct to Sun 1 Nov 2026") && r.days() == 7 && r.responses() == 8);

        RatingsReport cardsOnly = s.services(from, to, "Close and replace", null);
        check("topic filter: only Close and replace (3 ratings), and the rows carry no department", cardsOnly.rows().size() == 1 && cardsOnly.responses() == 3 && cardsOnly.rows().get(0).detail().isEmpty());
        RatingsReport oneService = s.services(from, to, "Emergency freeze", null);
        check("service filter: only that service", oneService.rows().size() == 1 && oneService.responses() == 1);
        RatingsReport fiveStars = s.services(from, to, null, "5");
        check("rating filter 5: three ratings, average 5.0", fiveStars.responses() == 3 && fiveStars.kpis().get(0).value().equals("5.0 / 5"));

        RatingsReport e = s.employees(from, to, null, null);
        check("employees table: sorted from the highest average, 4.3 (Ahmed) then 3.0 (Hussain)", e.rows().size() == 2 && e.rows().get(0).name().equals("Ahmed Hasan") && e.rows().get(0).average().equals("4.3") && e.rows().get(1).name().equals("Hussain Ali") && e.rows().get(1).average().equals("3.0"));
        check("employee details: role, closed chats counted per employee, change against the previous period", e.rows().get(1).detail().equals("Support Agent") && e.rows().get(1).chats().equals("10") && e.rows().get(1).change().equals("−1.0") && e.rows().get(1).changeTone().equals("down") && e.rows().get(0).chats().equals("6"));
        check("employees: both are below the 4.5 target and both have a low sample (fewer than 10 ratings)", e.rows().stream().allMatch(x -> x.needsReview() && x.lowSample()));
        check("employee kpis: 2 / 2 rated, 2 below target, 2 low sample", e.kpis().get(2).value().equals("2 / 2") && e.kpis().get(3).value().equals("2") && e.kpis().get(3).note().equals("Target ≥ 4.5 · 2 low sample"));
        check("coaching focus is the lowest employee and warns about the small sample", e.focusTitle().equals("Coaching focus · Hussain Ali") && e.focusText().contains("fell to 3.0") && e.focusText().contains("direction"));
        RatingsReport oneEmployee = s.employees(from, to, uid(6), null);
        check("employee filter: only Ahmed's 4 ratings", oneEmployee.rows().size() == 1 && oneEmployee.responses() == 4);

        String csv = s.csv(e);
        check("csv: a header and one line per employee, names quoted, no customer data", csv.startsWith("Name,Detail,Average") && csv.split("\n").length == 3 && csv.contains("\"Ahmed Hasan\",\"Support Agent\",4.3,4,6,75%"));

        RatingsReport empty = s.services(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 7), null, null);
        check("a period without ratings: no rows, dashes instead of numbers, no focus, no crash", empty.rows().isEmpty() && empty.kpis().get(0).value().equals("—") && empty.focusTitle().isEmpty() && empty.trend().dots().isEmpty());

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
        check("a rejected chat cannot be rated", refusedWith(() -> rs.rate("CHT-4", 5, null)) != null);
        ChatSession active = mock(ChatSession.class); when(active.getStatus()).thenReturn(ChatStatus.ACTIVE); when(active.getAgentId()).thenReturn(uid(5));
        check("not offered while the chat is active", !rs.canRate(active));

        rs.rate("CHT-1", 5, "  Very helpful  ");
        verify(ratings).saveAndFlush(argThat(x -> uid(9).equals(x.getChatId()) && x.getStars() == 5 && "Very helpful".equals(x.getComment())));
        check("a rating is saved with the trimmed comment", true);
        check("0 and 6 stars are refused", refusedWith(() -> rs.rate("CHT-1", 0, null)) != null && refusedWith(() -> rs.rate("CHT-1", 6, null)) != null);
        check("a comment over 500 characters is refused", refusedWith(() -> rs.rate("CHT-1", 4, "x".repeat(501))) != null);
        check("an unknown chat, an active chat and a chat without an agent cannot be rated", refusedWith(() -> rs.rate("CHT-X", 4, null)) != null);
        when(chats.findByChatNumber("CHT-2")).thenReturn(Optional.of(active)); when(chats.findByChatNumber("CHT-3")).thenReturn(Optional.of(noAgent));
        check("... active", refusedWith(() -> rs.rate("CHT-2", 4, null)) != null);
        check("... no agent", refusedWith(() -> rs.rate("CHT-3", 4, null)) != null);
        when(ratings.existsByChatId(uid(9))).thenReturn(true);
        check("rating twice is refused", String.valueOf(refusedWith(() -> rs.rate("CHT-1", 4, null))).contains("already rated"));
        when(ratings.existsByChatId(uid(9))).thenReturn(false);
        when(ratings.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        check("two submits at the same moment: the database rule gives the same clear answer", String.valueOf(refusedWith(() -> rs.rate("CHT-1", 4, null))).contains("already rated"));

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
