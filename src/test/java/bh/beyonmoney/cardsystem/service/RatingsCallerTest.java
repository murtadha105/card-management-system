package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.Mockito.*;

import bh.beyonmoney.cardsystem.staff.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;

/** The feedback table: who may be named, and the chat start time */
class RatingsCallerTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static void named(UUID id, String name, String phone, boolean knownCustomer, LocalDateTime started) {
        ChatSession c = mock(ChatSession.class);
        when(c.getId()).thenReturn(id); when(c.getAgentId()).thenReturn(uid(5)); when(c.getStatus()).thenReturn(ChatStatus.ENDED);
        when(c.getChatNumber()).thenReturn("CH-" + id.hashCode());
        when(c.getTypedName()).thenReturn(name); when(c.getTypedPhone()).thenReturn(phone);
        when(c.isRecordFound()).thenReturn(knownCustomer); when(c.getStartedAt()).thenReturn(started);
        RatingsServiceTest.chatsById.put(id, c);
    }

    @Test
    void everythingHolds() {
        RatingsServiceTest.allRatings.clear(); RatingsServiceTest.chatsById.clear(); RatingsServiceTest.allRequests.clear();
        LocalDateTime at = LocalDateTime.of(2026, 11, 10, 12, 0);
        named(uid(21), "Known Customer", "33111111", true, LocalDateTime.of(2026, 11, 10, 11, 30));   // thumbs down, no permission
        named(uid(22), "Agreed Customer", "33222222", true, null);                                      // thumbs down, agreed
        named(uid(23), "Outside Caller", "33333333", false, null);                                      // not a customer
        RatingsServiceTest.rating(uid(21), false, false, at);
        RatingsServiceTest.rating(uid(22), false, true, at.plusMinutes(1));
        RatingsServiceTest.rating(uid(23), true, false, at.plusMinutes(2));
        RatingsService s = RatingsServiceTest.build(3);
        List<RatingsService.CommentRow> rows = s.comments(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, null, null);

        RatingsService.CommentRow known = rows.stream().filter(r -> !r.contactOk() && !r.caller()).findFirst().orElseThrow();
        RatingsService.CommentRow agreed = rows.stream().filter(RatingsService.CommentRow::contactOk).findFirst().orElseThrow();
        RatingsService.CommentRow caller = rows.stream().filter(RatingsService.CommentRow::caller).findFirst().orElseThrow();

        check("a known customer who did not agree is named, but the phone is not shown", known.customerName().equals("Known Customer") && known.customerPhone().isEmpty() && !known.contactOk() && !known.caller());
        check("a customer who agreed is named, with the phone, and appears in the contact list", agreed.customerName().equals("Agreed Customer") && agreed.customerPhone().equals("33222222") && !agreed.caller());
        check("a caller who is not a customer is named, and the phone is shown only if the caller agreed", caller.customerName().equals("Outside Caller") && caller.solved() && (caller.contactOk() ? caller.customerPhone().equals("33333333") : caller.customerPhone().isEmpty()));
        check("the chat start time is shown when known and empty when not", !known.chatStarted().isEmpty() && agreed.chatStarted().isEmpty());
        check("the list has all three answers", rows.size() == 3);
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
    @Test
    void changeIsShownOnlyWithEnoughAnswers() {
        RatingsServiceTest.allRatings.clear(); RatingsServiceTest.chatsById.clear(); RatingsServiceTest.allRequests.clear();
        // this week (26 Oct to 1 Nov): 10 answers, 6 solved; the week before: 10 answers, 8 solved
        for (int i = 0; i < 10; i++) {
            named(uid(100 + i), "A" + i, "33000000", true, null);
            RatingsServiceTest.rating(uid(100 + i), i < 6, false, LocalDateTime.of(2026, 10, 28, 10, i));
            named(uid(200 + i), "B" + i, "33000001", true, null);
            RatingsServiceTest.rating(uid(200 + i), i < 8, false, LocalDateTime.of(2026, 10, 21, 10, i));
        }
        RatingsService s = RatingsServiceTest.build(20);
        RatingsReport r = s.services(LocalDate.of(2026, 10, 26), LocalDate.of(2026, 11, 1), null, null);
        org.junit.jupiter.api.Assertions.assertEquals("−20 pp vs previous 7 days", r.kpis().get(0).note());
        org.junit.jupiter.api.Assertions.assertEquals("−20 pp", r.rows().get(0).change());
        org.junit.jupiter.api.Assertions.assertEquals("down", r.rows().get(0).changeTone());
    }
}
