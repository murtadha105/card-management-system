package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.chat.ChatHub;
import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Customer request status: lookup, privacy, blocking after wrong tries */
class RequestStatusServiceTest {
    private static final java.util.List<org.junit.jupiter.api.function.Executable> RESULTS = new java.util.ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }
    static String refusedWith(Runnable r) { try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    static CardRequest req(String no, RequestType type, RequestStatus status, LocalDateTime decided) {
        CardRequest r = mock(CardRequest.class);
        when(r.getRequestNo()).thenReturn(no); when(r.getRequestType()).thenReturn(type); when(r.getStatus()).thenReturn(status);
        when(r.getCardId()).thenReturn(uid(11)); when(r.getCreatedAt()).thenReturn(LocalDateTime.of(2026, 11, 2, 13, 4)); when(r.getDecidedAt()).thenReturn(decided);
        when(r.getChatId()).thenReturn(uid(44));
        return r;
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Customer request status: lookup, privacy, blocking after wrong tries")
    void everythingHolds() throws Exception {
        RESULTS.clear();
        // ---------- the limiter
        AtomicReference<LocalDateTime> now = new AtomicReference<>(LocalDateTime.of(2026, 11, 2, 12, 0));
        AttemptLimiter limiter = new AttemptLimiter(now::get);
        for (int i = 0; i < 4; i++) limiter.recordFailure("k");
        check("4 wrong tries: not blocked yet", !limiter.isBlocked("k"));
        limiter.recordFailure("k");
        check("5th wrong try: blocked", limiter.isBlocked("k") && !limiter.isBlocked("other"));
        now.set(now.get().plusMinutes(16));
        check("after 16 minutes the wrong tries are forgotten", !limiter.isBlocked("k"));
        for (int i = 0; i < 5; i++) limiter.recordFailure("k2");
        limiter.clear("k2");
        check("a right answer clears the key", !limiter.isBlocked("k2"));

        // ---------- the check
        CustomerRepository customers = mock(CustomerRepository.class); CardRequestRepository requests = mock(CardRequestRepository.class); CardRepository cards = mock(CardRepository.class);
        Customer omar = mock(Customer.class);
        when(omar.getId()).thenReturn(uid(33)); when(omar.getMobile()).thenReturn("33100010"); when(omar.getCpr()).thenReturn("990000010"); when(omar.getEmail()).thenReturn("Omar.F@Example.com");
        when(customers.findByMobile("33100010")).thenReturn(Optional.of(omar)); when(customers.findByMobile("33100011")).thenReturn(Optional.empty());
        Card card = mock(Card.class); when(card.getLast4()).thenReturn("4867"); when(cards.findById(uid(11))).thenReturn(Optional.of(card));
        RequestStatusService s = new RequestStatusService(customers, requests, cards, new AttemptLimiter());

        check("mobile + CPR: ok (+973, spaces and dashes in the mobile and the CPR are accepted)", uid(33).equals(s.verify("+973 3310-0010", "cpr", "990-000-010", "1.1.1.1")));
        check("mobile + email: ok, and the email is compared without caring about capital letters", uid(33).equals(s.verify("33100010", "email", "  omar.f@example.com ", "1.1.1.2")));
        String m1 = refusedWith(() -> s.verify("33100010", "cpr", "990000099", "2.2.2.1"));
        String m2 = refusedWith(() -> s.verify("33100011", "cpr", "990000010", "2.2.2.2"));
        String m3 = refusedWith(() -> s.verify("12", "cpr", "990000010", "2.2.2.3"));
        String m4 = refusedWith(() -> s.verify("33100010", "email", "someone@else.com", "2.2.2.4"));
        String m5 = refusedWith(() -> s.verify("33100010", "password", "990000010", "2.2.2.5"));
        String m6 = refusedWith(() -> s.verify("33100010", "cpr", "", "2.2.2.6"));
        check("wrong CPR, unknown mobile, bad mobile, wrong email, unknown method, empty secret: all get the same answer",
                RequestStatusService.NOT_FOUND.equals(m1) && RequestStatusService.NOT_FOUND.equals(m2) && RequestStatusService.NOT_FOUND.equals(m3)
                        && RequestStatusService.NOT_FOUND.equals(m4) && RequestStatusService.NOT_FOUND.equals(m5) && RequestStatusService.NOT_FOUND.equals(m6));
        verify(customers, never()).findByMobile("12");
        check("a text that is not a mobile never reaches the database", true);

        for (int i = 0; i < 5; i++) refusedWith(() -> s.verify("33100010", "cpr", "000000000", "3.3.3.3"));
        check("5 wrong tries from one place: blocked even with the right details", RequestStatusService.TOO_MANY.equals(refusedWith(() -> s.verify("33100010", "cpr", "990000010", "3.3.3.3"))));
        check("a different place is blocked too once the mobile itself was guessed 5 times", RequestStatusService.TOO_MANY.equals(refusedWith(() -> s.verify("33100010", "cpr", "990000010", "4.4.4.4"))));
        check("a mobile guessed 5 times is blocked from everywhere, but a different mobile and place work", RequestStatusService.NOT_FOUND.equals(refusedWith(() -> s.verify("33100011", "cpr", "990000010", "5.5.5.5"))));

        RequestStatusService s2 = new RequestStatusService(customers, requests, cards, new AttemptLimiter());
        for (int i = 0; i < 4; i++) refusedWith(() -> s2.verify("33100010", "cpr", "000000000", "6.6.6.6"));
        s2.verify("33100010", "cpr", "990000010", "6.6.6.6");
        for (int i = 0; i < 4; i++) refusedWith(() -> s2.verify("33100010", "cpr", "000000000", "6.6.6.6"));
        check("4 wrong, 1 right, 4 wrong, and the next wrong one is still just a wrong answer (the right one cleared the count)", RequestStatusService.NOT_FOUND.equals(refusedWith(() -> s2.verify("33100010", "cpr", "000000000", "6.6.6.6"))));

        // ---------- what the customer reads
        List<CardRequest> list = new ArrayList<>();
        list.add(req("REQ-1", RequestType.REFUND, RequestStatus.PENDING, null));
        list.add(req("REQ-2", RequestType.REFUND, RequestStatus.IN_REVIEW, null));
        list.add(req("REQ-3", RequestType.UNBLOCK, RequestStatus.EXECUTED, LocalDateTime.of(2026, 11, 2, 15, 30)));
        list.add(req("REQ-4", RequestType.CLOSE_REPLACE, RequestStatus.REJECTED, LocalDateTime.of(2026, 11, 2, 16, 0)));
        list.add(req("REQ-5", RequestType.CLOSE_REPLACE, RequestStatus.WAITING_FOR_BALANCE, null));
        when(requests.findByCustomerIdOrderByCreatedAtDesc(uid(33))).thenReturn(list);
        List<CustomerRequestView> v = s.requestsOf(uid(33));
        check("pending: Received, only the first step, no finish time", v.get(0).status().equals("Received") && v.get(0).received() && !v.get(0).inReview() && !v.get(0).finished() && v.get(0).finishedAt().isEmpty() && v.get(0).tone().equals("in"));
        check("in review: two steps and the team-is-checking sentence", v.get(1).status().equals("In review") && v.get(1).inReview() && !v.get(1).finished() && v.get(1).message().equals("The team is checking your request now."));
        check("completed unblock: three steps, 'Your card is active again.', finish time shown, green", v.get(2).finished() && v.get(2).finalStep().equals("Completed") && v.get(2).message().equals("Your card is active again.") && v.get(2).finishedAt().equals("02 Nov 15:30") && v.get(2).tone().equals("ok"));
        check("rejected: 'Not approved' with no internal reason, only asks the customer to write in the chat", v.get(3).status().equals("Not approved") && v.get(3).finalStep().equals("Not approved") && v.get(3).tone().equals("no") && v.get(3).message().contains("tell us in the chat"));
        check("waiting for balance: warning tone and the top-up sentence", v.get(4).tone().equals("warn") && v.get(4).message().contains("top up your wallet"));
        check("card shows its last 4 digits only, title and request number are plain words", v.get(0).card().equals("•••• 4867") && v.get(0).title().equals("Refund of a payment") && v.get(0).requestNo().equals("REQ-1"));
        boolean noInternal = v.stream().noneMatch(x -> (x.message() + x.title() + x.status()).matches("(?is).*(fraud|cards team|agent name|decision).*"));
        check("nothing about teams, staff or decisions leaks into the customer's words", noInternal);
        List<CardRequest> many = new ArrayList<>();
        for (int i = 0; i < 12; i++) many.add(req("REQ-" + i, RequestType.UNBLOCK, RequestStatus.PENDING, null));
        when(requests.findByCustomerIdOrderByCreatedAtDesc(uid(34))).thenReturn(many);
        check("only the latest 10 are shown", s.requestsOf(uid(34)).size() == 10);

        // ---------- the chat notice
        CardRequestRepository rr = mock(CardRequestRepository.class); ChatSessionRepository cr = mock(ChatSessionRepository.class);
        ChatMessageService ms = mock(ChatMessageService.class); ChatHub hub = mock(ChatHub.class);
        RequestNoticeService notice = new RequestNoticeService(rr, cr, ms, hub);
        ChatSession open = mock(ChatSession.class); when(open.getStatus()).thenReturn(ChatStatus.ACTIVE); when(open.getChatNumber()).thenReturn("CHT-9");
        when(cr.findById(uid(44))).thenReturn(Optional.of(open));
        MessageView posted = new MessageView("SYSTEM", "System", "x", "13:00");
        when(ms.post(eq("CHT-9"), eq(MessageSender.SYSTEM), isNull(), anyString())).thenReturn(Optional.of(posted));

        CardRequest done = req("REQ-3", RequestType.UNBLOCK, RequestStatus.EXECUTED, LocalDateTime.now());
        when(rr.findByRequestNo("REQ-3")).thenReturn(Optional.of(done));
        check("executed request, chat open: a system message is posted and sent to the customer's screen", notice.tellCustomer("REQ-3"));
        verify(ms).post("CHT-9", MessageSender.SYSTEM, null, "Update on your request REQ-3: Your card is active again.");
        verify(hub).broadcastMessage("CHT-9", posted);
        check("the message is the same sentence the status page shows", true);

        CardRequest rejected = req("REQ-4", RequestType.CLOSE_REPLACE, RequestStatus.REJECTED, LocalDateTime.now());
        when(rr.findByRequestNo("REQ-4")).thenReturn(Optional.of(rejected));
        check("rejected request: told too", notice.tellCustomer("REQ-4"));
        CardRequest waiting = req("REQ-5", RequestType.CLOSE_REPLACE, RequestStatus.WAITING_FOR_BALANCE, null);
        when(rr.findByRequestNo("REQ-5")).thenReturn(Optional.of(waiting));
        check("waiting for the wallet: told too", notice.tellCustomer("REQ-5"));
        CardRequest review = req("REQ-2", RequestType.REFUND, RequestStatus.IN_REVIEW, null);
        when(rr.findByRequestNo("REQ-2")).thenReturn(Optional.of(review));
        check("opened for review is not news: nothing is sent", !notice.tellCustomer("REQ-2"));
        ChatSession ended = mock(ChatSession.class); when(ended.getStatus()).thenReturn(ChatStatus.ENDED);
        CardRequest oldChat = req("REQ-6", RequestType.UNBLOCK, RequestStatus.EXECUTED, LocalDateTime.now());
        when(oldChat.getChatId()).thenReturn(uid(55)); when(cr.findById(uid(55))).thenReturn(Optional.of(ended)); when(rr.findByRequestNo("REQ-6")).thenReturn(Optional.of(oldChat));
        check("chat already ended: nothing is sent (the customer finds the answer on the status page)", !notice.tellCustomer("REQ-6"));
        check("unknown request number: nothing happens", !notice.tellCustomer("REQ-X"));
        when(ms.post(anyString(), any(), any(), anyString())).thenThrow(new RuntimeException("socket closed"));
        check("a problem with the chat never breaks the employee's action", !notice.tellCustomer("REQ-3"));

        // ---------- this visit only
        Map<String, Object> store = new HashMap<>();
        HttpSession session = mock(HttpSession.class);
        doAnswer(i -> { store.put(i.getArgument(0), i.getArgument(1)); return null; }).when(session).setAttribute(anyString(), any());
        when(session.getAttribute(anyString())).thenAnswer(i -> store.get((String) i.getArgument(0)));
        doAnswer(i -> { store.remove((String) i.getArgument(0)); return null; }).when(session).removeAttribute(anyString());
        RequestStatusSession remembered = new RequestStatusSession();
        check("nobody checked yet: no customer", remembered.customerId(session) == null);
        remembered.remember(session, uid(33));
        check("after the check the customer is remembered for this visit", uid(33).equals(remembered.customerId(session)));
        remembered.forget(session);
        check("'Close and forget' removes it", remembered.customerId(session) == null);
        remembered.remember(session, uid(33)); store.put("requestStatus.checkedAt", LocalDateTime.now().minusMinutes(21));
        check("a check older than 20 minutes is forgotten", remembered.customerId(session) == null && store.isEmpty());

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
