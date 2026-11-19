package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

/** One line in the bell of a staff member: what happened, and the request or chat it is about. */
@Entity
@Table(name = "notification")
public class Notification {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Enumerated(EnumType.STRING)
    @Column(name = "notif_type", nullable = false)
    private NotificationType type;

    @Column(name = "message", nullable = false, length = 255)
    private String message;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "chat_id")
    private UUID chatId;

    @Column(name = "is_read", nullable = false)
    private boolean seen;

    @Column(name = "cleared", nullable = false)
    private boolean cleared;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    protected Notification() { }

    public Notification(UUID recipientId, NotificationType type, String message, UUID requestId, UUID chatId) {
        this.recipientId = recipientId;
        this.type = type;
        this.message = clip(message);
        this.requestId = requestId;
        this.chatId = chatId;
    }

    /** The longest message the table keeps. The same cut is used before the duplicate check. */
    public static String clip(String message) {
        return message.length() > 255 ? message.substring(0, 255) : message;
    }

    /** Hides the line from the bell. The row stays, so the same event is not written again. */
    public void clear() {
        this.cleared = true;
        this.seen = true;
    }

    public void markRead(LocalDateTime when) {
        if (!seen) {
            seen = true;
            readAt = when;
        }
    }

    public UUID getId() { return id; }
    public UUID getRecipientId() { return recipientId; }
    public NotificationType getType() { return type; }
    public String getMessage() { return message; }
    public UUID getRequestId() { return requestId; }
    public UUID getChatId() { return chatId; }
    public boolean isRead() { return seen; }
    public boolean isCleared() { return cleared; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReadAt() { return readAt; }
}
