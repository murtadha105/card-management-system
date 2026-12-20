package bh.beyonmoney.cardsystem.service;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Turns what happened in the system into lines of the bell. It looks at the database every few seconds and does
 * not touch the services that make requests, chats or locks, so those keep working as they are tested.
 * It reads the last two minutes each time and writes a line only when the same line does not exist yet, so a
 * restart or a slow round cannot make doubles and cannot lose an event.
 */
@Component
public class NotificationFeeder {

    private static final Logger log = LoggerFactory.getLogger(NotificationFeeder.class);

    /** How far back each round looks. */
    private static final int LOOK_BACK_MINUTES = 2;
    /** Used when the overdue_after_hours setting is missing (same rule as the dashboard). */
    private static final int DEFAULT_OVERDUE_HOURS = 12;
    private static final DateTimeFormatter HOUR_MINUTE = DateTimeFormatter.ofPattern("d MMM HH:mm", java.util.Locale.ENGLISH);

    private final CardRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final ChatSessionRepository chats;
    private final AccessRequestRepository access;
    private final AuditLogRepository audit;
    private final StaffAccountRepository staff;
    private final NotificationRepository notifications;
    private final SettingsService settings;

    public NotificationFeeder(CardRequestRepository requests, RequestStatusHistoryRepository history,
                              ChatSessionRepository chats, AccessRequestRepository access, AuditLogRepository audit,
                              StaffAccountRepository staff, NotificationRepository notifications) {
        this(requests, history, chats, access, audit, staff, notifications, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public NotificationFeeder(CardRequestRepository requests, RequestStatusHistoryRepository history,
                              ChatSessionRepository chats, AccessRequestRepository access, AuditLogRepository audit,
                              StaffAccountRepository staff, NotificationRepository notifications,
                              SettingsService settings) {
        this.settings = settings;
        this.requests = requests;
        this.history = history;
        this.chats = chats;
        this.access = access;
        this.audit = audit;
        this.staff = staff;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelay = 5_000, initialDelay = 15_000)
    public void run() {
        try {
            feed(LocalDateTime.now());
        } catch (RuntimeException e) {
            log.warn("The notification round failed: {}", e.getMessage());
        }
    }

    @Transactional
    public void feed(LocalDateTime now) {
        LocalDateTime since = now.minusMinutes(LOOK_BACK_MINUTES);

        for (CardRequest r : requests.findByCreatedAtGreaterThanEqual(since)) {
            String who = name(r.getCreatedBy());
            tell(team(r.getOwnerTeam()), NotificationType.REQUEST_CREATED,
                    who + " created " + label(r) + " request " + r.getRequestNo(), r.getId(), null);
        }

        for (RequestStatusHistory h : history.findByChangedAtGreaterThanEqual(since)) {
            if (h.getNewStatus() != RequestStatus.EXECUTED && h.getNewStatus() != RequestStatus.REJECTED) {
                continue;
            }
            requests.findById(h.getRequestId()).ifPresent(r -> {
                if (!r.getCreatedBy().equals(h.getChangedBy())) {
                    tell(List.of(r.getCreatedBy()), NotificationType.REQUEST_DECIDED,
                            "Request " + r.getRequestNo() + " was " + h.getNewStatus().name().toLowerCase(), r.getId(), null);
                }
            });
        }

        for (ChatSession c : chats.findByStatusAndStartedAtGreaterThanEqual(ChatStatus.WAITING, since)) {
            tell(ids(Role.SUPPORT_AGENT), NotificationType.CHAT_WAITING,
                    "Chat " + c.getChatNumber() + " is waiting for an agent", null, null);
        }

        for (AccessRequest a : access.findByStatusAndRequestedAtGreaterThanEqual(AccessRequestStatus.PENDING, since)) {
            tell(ids(Role.SYSTEM_ADMIN), NotificationType.ACCESS_REQUEST,
                    name(a.getStaffId()) + " asked for access (" + HOUR_MINUTE.format(a.getRequestedAt()) + ")", null, null);
        }

        for (AuditLog l : audit.findByActionAndCreatedAtGreaterThanEqual("ACCOUNT_LOCKED", since)) {
            tell(ids(Role.SYSTEM_ADMIN), NotificationType.ACCOUNT_LOCKED,
                    l.getDetails() + " (" + HOUR_MINUTE.format(l.getCreatedAt()) + ")", null, null);
        }

        // A request that has just passed the overdue time. Older ones are not reported, so the first round after the
        // update does not flood the bell with the old history.
        int overdueHours = settings == null ? DEFAULT_OVERDUE_HOURS
                : settings.intValue("overdue_after_hours", DEFAULT_OVERDUE_HOURS);
        LocalDateTime overdueBefore = now.minusHours(overdueHours);
        LocalDateTime overdueAfter = overdueBefore.minusMinutes(LOOK_BACK_MINUTES + 1);
        for (CardRequest r : requests.findByStatusIn(List.of(RequestStatus.PENDING, RequestStatus.IN_REVIEW))) {
            if (r.getCreatedAt() != null && !r.getCreatedAt().isAfter(overdueBefore) && r.getCreatedAt().isAfter(overdueAfter)) {
                tell(team(r.getOwnerTeam()), NotificationType.REQUEST_OVERDUE,
                        "Request " + r.getRequestNo() + " has waited more than " + overdueHours + " hours", r.getId(), null);
            }
        }
    }

    private void tell(List<UUID> recipients, NotificationType type, String message, UUID requestId, UUID chatId) {
        String text = Notification.clip(message);   // the same cut as in the table, so the check finds the line again
        for (UUID recipient : recipients) {
            if (!notifications.existsByRecipientIdAndTypeAndMessage(recipient, type, text)) {
                notifications.save(new Notification(recipient, type, text, requestId, chatId));
            }
        }
    }

    private List<UUID> team(RequestTeam team) {
        return ids(team == RequestTeam.FRAUD_MANAGER ? Role.FRAUD_MANAGER : Role.CARDS_TEAM);
    }

    private List<UUID> ids(Role role) {
        return staff.findByRoleAndStatus(role, AccountStatus.ACTIVE).stream().map(StaffAccount::getId).toList();
    }

    private String name(UUID staffId) {
        return staff.findById(staffId).map(StaffAccount::getFullName).orElse("A staff member");
    }

    private String label(CardRequest r) {
        return r.getRequestType() == null ? "a" : r.getRequestType().name().toLowerCase().replace('_', ' ');
    }
}
