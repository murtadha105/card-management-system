package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.AccessRequestRepository;
import bh.beyonmoney.cardsystem.repository.AuditLogRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.NotificationRepository;
import bh.beyonmoney.cardsystem.repository.RequestStatusHistoryRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccessRequest;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditLog;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import bh.beyonmoney.cardsystem.staff.Notification;
import bh.beyonmoney.cardsystem.staff.NotificationType;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatusHistory;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** The notification bell: who is told about what, no duplicates, and where a click leads */
class NotificationTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 18, 12, 0);

    static StaffAccount staff(int n, String name, String email, Role role) {
        StaffAccount s = mock(StaffAccount.class);
        when(s.getId()).thenReturn(uid(n)); when(s.getFullName()).thenReturn(name); when(s.getEmail()).thenReturn(email);
        when(s.getRole()).thenReturn(role); when(s.getStatus()).thenReturn(AccountStatus.ACTIVE);
        return s;
    }

    /** The notification table in memory: saving adds a row, the duplicate check looks at the rows. */
    static class Fixture {
        final List<Notification> rows = new ArrayList<>();
        final NotificationRepository notes = mock(NotificationRepository.class);
        final CardRequestRepository requests = mock(CardRequestRepository.class);
        final RequestStatusHistoryRepository history = mock(RequestStatusHistoryRepository.class);
        final ChatSessionRepository chats = mock(ChatSessionRepository.class);
        final AccessRequestRepository access = mock(AccessRequestRepository.class);
        final AuditLogRepository audit = mock(AuditLogRepository.class);
        final StaffAccountRepository staffRepo = mock(StaffAccountRepository.class);
        final StaffAccount agent = staff(1, "Hussain Ali", "hussain@x.com", Role.SUPPORT_AGENT);
        final StaffAccount cards = staff(2, "Cara Cards", "cara@x.com", Role.CARDS_TEAM);
        final StaffAccount fraud = staff(3, "Frank Fraud", "frank@x.com", Role.FRAUD_MANAGER);
        final StaffAccount admin = staff(4, "Mariam Admin", "mariam@x.com", Role.SYSTEM_ADMIN);
        final NotificationFeeder feeder;

        Fixture() {
            when(notes.save(any(Notification.class))).thenAnswer(i -> { rows.add(i.getArgument(0)); return i.getArgument(0); });
            when(notes.existsByRecipientIdAndTypeAndMessage(any(), any(), anyString())).thenAnswer(i ->
                    rows.stream().anyMatch(n -> n.getRecipientId().equals(i.getArgument(0)) && n.getType() == i.getArgument(1)
                            && n.getMessage().equals(i.getArgument(2))));
            for (Role r : Role.values()) { when(staffRepo.findByRoleAndStatus(r, AccountStatus.ACTIVE)).thenReturn(List.of()); }
            when(staffRepo.findByRoleAndStatus(Role.SUPPORT_AGENT, AccountStatus.ACTIVE)).thenReturn(List.of(agent));
            when(staffRepo.findByRoleAndStatus(Role.CARDS_TEAM, AccountStatus.ACTIVE)).thenReturn(List.of(cards));
            when(staffRepo.findByRoleAndStatus(Role.FRAUD_MANAGER, AccountStatus.ACTIVE)).thenReturn(List.of(fraud));
            when(staffRepo.findByRoleAndStatus(Role.SYSTEM_ADMIN, AccountStatus.ACTIVE)).thenReturn(List.of(admin));
            when(staffRepo.findById(uid(1))).thenReturn(Optional.of(agent));
            feeder = new NotificationFeeder(requests, history, chats, access, audit, staffRepo, notes);
        }

        List<Notification> to(StaffAccount s) { return rows.stream().filter(n -> n.getRecipientId().equals(s.getId())).toList(); }
    }

    static CardRequest request(String no, RequestTeam team, RequestStatus status, LocalDateTime created) {
        CardRequest r = mock(CardRequest.class);
        when(r.getId()).thenReturn(uid(50)); when(r.getRequestNo()).thenReturn(no); when(r.getOwnerTeam()).thenReturn(team);
        when(r.getStatus()).thenReturn(status); when(r.getCreatedBy()).thenReturn(uid(1)); when(r.getCreatedAt()).thenReturn(created);
        when(r.getRequestType()).thenReturn(bh.beyonmoney.cardsystem.staff.RequestType.values()[0]);
        return r;
    }

    @Test
    void everythingHolds() {
        // a new request goes to the owning team only, and only once
        Fixture f = new Fixture();
        CardRequest req = request("RQ-1", RequestTeam.CARDS_TEAM, RequestStatus.PENDING, NOW.minusSeconds(10));
        when(f.requests.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(req));
        f.feeder.feed(NOW);
        check("a new request notifies the Cards team", f.to(f.cards).size() == 1 && f.to(f.cards).get(0).getType() == NotificationType.REQUEST_CREATED);
        check("the message names the agent and the request", f.to(f.cards).get(0).getMessage().contains("Hussain Ali") && f.to(f.cards).get(0).getMessage().contains("RQ-1"));
        check("the Fraud manager is not told about a Cards request", f.to(f.fraud).isEmpty());
        f.feeder.feed(NOW.plusSeconds(5));
        check("the next round does not repeat the notification", f.to(f.cards).size() == 1);

        // a request for the Fraud manager
        Fixture g = new Fixture();
        CardRequest built1 = request("RQ-2", RequestTeam.FRAUD_MANAGER, RequestStatus.PENDING, NOW);
        when(g.requests.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(built1));
        g.feeder.feed(NOW);
        check("a Fraud request notifies the Fraud manager only", g.to(g.fraud).size() == 1 && g.to(g.cards).isEmpty());

        // a decision goes back to the agent who made the request
        Fixture h = new Fixture();
        RequestStatusHistory done = mock(RequestStatusHistory.class);
        when(done.getRequestId()).thenReturn(uid(50)); when(done.getNewStatus()).thenReturn(RequestStatus.EXECUTED); when(done.getChangedBy()).thenReturn(uid(2));
        when(h.history.findByChangedAtGreaterThanEqual(any())).thenReturn(List.of(done));
        CardRequest built2 = request("RQ-3", RequestTeam.CARDS_TEAM, RequestStatus.EXECUTED, NOW.minusHours(1));
        when(h.requests.findById(uid(50))).thenReturn(Optional.of(built2));
        h.feeder.feed(NOW);
        check("a decision notifies the agent who created the request", h.to(h.agent).size() == 1 && h.to(h.agent).get(0).getType() == NotificationType.REQUEST_DECIDED
                && h.to(h.agent).get(0).getMessage().contains("RQ-3") && h.to(h.agent).get(0).getMessage().toLowerCase().contains("executed"));
        RequestStatusHistory pending = mock(RequestStatusHistory.class);
        when(pending.getRequestId()).thenReturn(uid(50)); when(pending.getNewStatus()).thenReturn(RequestStatus.PENDING); when(pending.getChangedBy()).thenReturn(uid(1));
        Fixture h2 = new Fixture();
        when(h2.history.findByChangedAtGreaterThanEqual(any())).thenReturn(List.of(pending));
        CardRequest built3 = request("RQ-3", RequestTeam.CARDS_TEAM, RequestStatus.PENDING, NOW);
        when(h2.requests.findById(uid(50))).thenReturn(Optional.of(built3));
        h2.feeder.feed(NOW);
        check("opening a request (the first status) is not a decision", h2.to(h2.agent).isEmpty());

        // a waiting chat goes to every agent
        Fixture c = new Fixture();
        ChatSession chat = mock(ChatSession.class);
        when(chat.getChatNumber()).thenReturn("CHT-9"); when(chat.getStartedAt()).thenReturn(NOW);
        when(c.chats.findByStatusAndStartedAtGreaterThanEqual(eq(ChatStatus.WAITING), any())).thenReturn(List.of(chat));
        c.feeder.feed(NOW);
        check("a waiting chat notifies the agents", c.to(c.agent).size() == 1 && c.to(c.agent).get(0).getType() == NotificationType.CHAT_WAITING);

        // an access request and a locked account go to the System admin
        Fixture a = new Fixture();
        AccessRequest ar = mock(AccessRequest.class);
        when(ar.getStaffId()).thenReturn(uid(1)); when(ar.getRequestedAt()).thenReturn(NOW);
        when(a.access.findByStatusAndRequestedAtGreaterThanEqual(eq(AccessRequestStatus.PENDING), any())).thenReturn(List.of(ar));
        AuditLog locked = mock(AuditLog.class);
        when(locked.getDetails()).thenReturn("Locked hussain@x.com after 3 failed sign-ins within 60 minutes"); when(locked.getCreatedAt()).thenReturn(NOW);
        when(a.audit.findByActionAndCreatedAtGreaterThanEqual(eq("ACCOUNT_LOCKED"), any())).thenReturn(List.of(locked));
        a.feeder.feed(NOW);
        check("an access request and a locked account notify the System admin",
                a.to(a.admin).stream().anyMatch(n -> n.getType() == NotificationType.ACCESS_REQUEST)
                        && a.to(a.admin).stream().anyMatch(n -> n.getType() == NotificationType.ACCOUNT_LOCKED));

        // a cleared line is not written again, and a long message is not written again either
        Fixture k = new Fixture();
        CardRequest again = request("RQ-9", RequestTeam.CARDS_TEAM, RequestStatus.PENDING, NOW.minusSeconds(5));
        when(k.requests.findByCreatedAtGreaterThanEqual(any())).thenReturn(List.of(again));
        k.feeder.feed(NOW);
        k.rows.get(0).clear();
        k.feeder.feed(NOW.plusSeconds(5));
        check("a line the user cleared does not come back in the next round", k.rows.size() == 1 && k.rows.get(0).isCleared());
        Fixture lg = new Fixture();
        AuditLog longLock = mock(AuditLog.class);
        when(longLock.getDetails()).thenReturn("Locked " + "x".repeat(400) + "@x.com after 3 failed sign-ins");
        when(longLock.getCreatedAt()).thenReturn(NOW);
        when(lg.audit.findByActionAndCreatedAtGreaterThanEqual(eq("ACCOUNT_LOCKED"), any())).thenReturn(List.of(longLock));
        lg.feeder.feed(NOW); lg.feeder.feed(NOW.plusSeconds(5)); lg.feeder.feed(NOW.plusSeconds(10));
        check("a message longer than 255 characters is written only once", lg.to(lg.admin).size() == 1 && lg.to(lg.admin).get(0).getMessage().length() <= 255);
        Fixture dt = new Fixture();
        AccessRequest sameMinute = mock(AccessRequest.class);
        when(sameMinute.getStaffId()).thenReturn(uid(1));
        when(sameMinute.getRequestedAt()).thenReturn(NOW);
        when(dt.access.findByStatusAndRequestedAtGreaterThanEqual(eq(AccessRequestStatus.PENDING), any())).thenReturn(List.of(sameMinute));
        dt.feeder.feed(NOW);
        check("an access request message carries the date, so the same minute on another day is a new line", dt.to(dt.admin).get(0).getMessage().contains("Nov"));

        // an overdue request (more than 12 hours) is flagged once to the owning team
        Fixture o = new Fixture();
        CardRequest built4 = request("RQ-OLD", RequestTeam.FRAUD_MANAGER, RequestStatus.PENDING, NOW.minusHours(12).minusMinutes(1));
        when(o.requests.findByStatusIn(any())).thenReturn(List.of(built4));
        o.feeder.feed(NOW);
        check("a request waiting over 12 hours notifies its team", o.to(o.fraud).size() == 1 && o.to(o.fraud).get(0).getType() == NotificationType.REQUEST_OVERDUE);
        Fixture o2 = new Fixture();
        CardRequest built5 = request("RQ-ANCIENT", RequestTeam.FRAUD_MANAGER, RequestStatus.PENDING, NOW.minusDays(5));
        when(o2.requests.findByStatusIn(any())).thenReturn(List.of(built5));
        o2.feeder.feed(NOW);
        check("an old request from before the feature is not flagged", o2.to(o2.fraud).isEmpty());

        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }

    @Test
    void theBellListsOpensAndReadsOnlyYourOwn() {
        NotificationRepository notes = mock(NotificationRepository.class);
        StaffAccountRepository staffRepo = mock(StaffAccountRepository.class);
        CardRequestRepository requests = mock(CardRequestRepository.class);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        StaffAccount cards = staff(2, "Cara Cards", "cara@x.com", Role.CARDS_TEAM);
        when(staffRepo.findByEmail("cara@x.com")).thenReturn(Optional.of(cards));
        NotificationService service = new NotificationService(notes, staffRepo, requests, chats);

        Notification mine = new Notification(uid(2), NotificationType.REQUEST_CREATED, "Hussain Ali created request RQ-7", uid(50), null);
        ReflectionTestUtils.setField(mine, "id", uid(70));
        when(notes.findById(uid(70))).thenReturn(Optional.of(mine));
        CardRequest built6 = request("RQ-7", RequestTeam.CARDS_TEAM, RequestStatus.PENDING, NOW);
        when(requests.findById(uid(50))).thenReturn(Optional.of(built6));
        when(notes.countByRecipientIdAndSeenFalseAndClearedFalse(uid(2))).thenReturn(3L);

        check("the count is the unread notifications of the signed-in staff member", service.unreadCount("cara@x.com") == 3);
        check("a Cards team click on a request opens its Cards page", service.open(uid(70), "cara@x.com").equals("/cards/requests/RQ-7"));
        check("opening marks it as read", mine.isRead());

        Notification other = new Notification(uid(3), NotificationType.REQUEST_CREATED, "x", uid(50), null);
        ReflectionTestUtils.setField(other, "id", uid(71));
        when(notes.findById(uid(71))).thenReturn(Optional.of(other));
        boolean refused = false;
        try { service.open(uid(71), "cara@x.com"); } catch (IllegalArgumentException e) { refused = true; }
        check("a notification of another staff member cannot be opened", refused && !other.isRead());

        StaffAccount fraud = staff(3, "Frank Fraud", "frank@x.com", Role.FRAUD_MANAGER);
        when(staffRepo.findByEmail("frank@x.com")).thenReturn(Optional.of(fraud));
        Notification forFraud = new Notification(uid(3), NotificationType.REQUEST_CREATED, "y", uid(50), null);
        ReflectionTestUtils.setField(forFraud, "id", uid(72));
        when(notes.findById(uid(72))).thenReturn(Optional.of(forFraud));
        check("a Fraud manager click opens the Fraud page", service.open(uid(72), "frank@x.com").equals("/fraud/requests/RQ-7"));

        StaffAccount agent = staff(1, "Hussain Ali", "hussain@x.com", Role.SUPPORT_AGENT);
        when(staffRepo.findByEmail("hussain@x.com")).thenReturn(Optional.of(agent));
        Notification decided = new Notification(uid(1), NotificationType.REQUEST_DECIDED, "z", uid(50), null);
        ReflectionTestUtils.setField(decided, "id", uid(73));
        when(notes.findById(uid(73))).thenReturn(Optional.of(decided));
        check("an agent opens a decided request on the agent page", service.open(uid(73), "hussain@x.com").equals("/agent/requests/RQ-7"));
        Notification waiting = new Notification(uid(1), NotificationType.CHAT_WAITING, "w", null, uid(60));
        ReflectionTestUtils.setField(waiting, "id", uid(74));
        when(notes.findById(uid(74))).thenReturn(Optional.of(waiting));
        check("a waiting chat opens the waiting list", service.open(uid(74), "hussain@x.com").equals("/agent/chats/waiting"));
        StaffAccount admin = staff(4, "Mariam Admin", "mariam@x.com", Role.SYSTEM_ADMIN);
        when(staffRepo.findByEmail("mariam@x.com")).thenReturn(Optional.of(admin));
        Notification ac = new Notification(uid(4), NotificationType.ACCESS_REQUEST, "a", null, null);
        ReflectionTestUtils.setField(ac, "id", uid(75));
        when(notes.findById(uid(75))).thenReturn(Optional.of(ac));
        check("an access request opens the admin requests page", service.open(uid(75), "mariam@x.com").equals("/admin/requests"));
        service.clear("cara@x.com");
        org.mockito.Mockito.verify(notes, org.mockito.Mockito.times(1)).clearAll(eq(uid(2)), any());
        org.mockito.Mockito.verify(notes, org.mockito.Mockito.never()).clearAll(eq(uid(3)), any());
        check("clearing removes the lines of the signed-in staff member only", true);
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
