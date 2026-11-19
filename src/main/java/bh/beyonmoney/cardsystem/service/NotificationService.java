package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.repository.NotificationRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.Notification;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * The bell of a staff member: the list, the number of unread lines, and what a click does. A member of staff
 * can only read and open their own lines.
 */
@Service
public class NotificationService {

    /** One line of the bell as the page shows it. */
    public record Item(String id, String type, String message, boolean read, String ago) { }

    private final NotificationRepository notifications;
    private final StaffAccountRepository staff;
    private final CardRequestRepository requests;
    private final ChatSessionRepository chats;

    public NotificationService(NotificationRepository notifications, StaffAccountRepository staff,
                               CardRequestRepository requests, ChatSessionRepository chats) {
        this.notifications = notifications;
        this.staff = staff;
        this.requests = requests;
        this.chats = chats;
    }

    @Transactional(readOnly = true)
    public long unreadCount(String email) {
        return notifications.countByRecipientIdAndSeenFalseAndClearedFalse(me(email).getId());
    }

    @Transactional(readOnly = true)
    public List<Item> latest(String email) {
        LocalDateTime now = LocalDateTime.now();
        return notifications.findTop15ByRecipientIdAndClearedFalseOrderByCreatedAtDescIdDesc(me(email).getId()).stream()
                .map(n -> new Item(n.getId().toString(), n.getType().name(), n.getMessage(), n.isRead(), ago(n.getCreatedAt(), now)))
                .toList();
    }

    /** Marks one line as read and says which page it leads to. */
    @Transactional
    public String open(UUID id, String email) {
        StaffAccount me = me(email);
        Notification n = notifications.findById(id).orElseThrow(() -> new IllegalArgumentException("Notification not found"));
        if (!n.getRecipientId().equals(me.getId())) {
            throw new IllegalArgumentException("Notification not found");
        }
        n.markRead(LocalDateTime.now());
        notifications.save(n);
        return target(n, me);
    }

    @Transactional
    public void readAll(String email) {
        notifications.markAllRead(me(email).getId(), LocalDateTime.now());
    }

    /** Hides all the lines of the signed-in staff member in the bell. */
    @Transactional
    public void clear(String email) {
        notifications.clearAll(me(email).getId(), LocalDateTime.now());
    }

    /** The page a line leads to, for the role of the person who clicks. */
    private String target(Notification n, StaffAccount me) {
        switch (n.getType()) {
            case REQUEST_CREATED, REQUEST_OVERDUE -> {
                String prefix = me.getRole() == bh.beyonmoney.cardsystem.staff.Role.FRAUD_MANAGER ? "/fraud/requests/" : "/cards/requests/";
                return requestNo(n).map(no -> prefix + no).orElse(prefix.substring(0, prefix.indexOf("requests")));
            }
            case REQUEST_DECIDED -> {
                return requestNo(n).map(no -> "/agent/requests/" + no).orElse("/agent/requests");
            }
            case CHAT_WAITING -> { return "/agent/chats/waiting"; }
            case ACCESS_REQUEST -> { return "/admin/requests"; }
            default -> { return "/admin"; }
        }
    }

    private java.util.Optional<String> requestNo(Notification n) {
        return n.getRequestId() == null ? java.util.Optional.empty()
                : requests.findById(n.getRequestId()).map(r -> r.getRequestNo());
    }

    private StaffAccount me(String email) {
        return staff.findByEmail(email == null ? "" : email.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
    }

    static String ago(LocalDateTime then, LocalDateTime now) {
        if (then == null) { return ""; }
        long minutes = Math.max(0, Duration.between(then, now).toMinutes());
        if (minutes < 1) { return "just now"; }
        if (minutes < 60) { return minutes + " min ago"; }
        long hours = minutes / 60;
        if (hours < 24) { return hours + (hours == 1 ? " hour ago" : " hours ago"); }
        long days = hours / 24;
        return days + (days == 1 ? " day ago" : " days ago");
    }
}
