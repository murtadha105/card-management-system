package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "staff_id")
    private UUID staffId;

    @Enumerated(EnumType.STRING)
    @Column(name = "staff_role", nullable = false)
    private ActorRole staffRole;

    @Column(name = "action", nullable = false, length = 40)
    private String action;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "card_id")
    private UUID cardId;

    @Column(name = "request_id")
    private UUID requestId;

    @Column(name = "chat_id")
    private UUID chatId;

    @Column(name = "details", length = 500)
    private String details;

    @Column(name = "device", length = 100)
    private String device;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AuditLog() { }

    public AuditLog(UUID staffId, ActorRole staffRole, AuditAction action,
                    String details, String device, String ipAddress) {
        this.staffId = staffId;
        this.staffRole = staffRole;
        this.action = action.name();
        this.details = details;
        this.device = device;
        this.ipAddress = ipAddress;
    }

    /** The same line, with the ids of what it is about. */
    public AuditLog(UUID staffId, ActorRole staffRole, AuditAction action, String details, String device,
                    String ipAddress, UUID customerId, UUID cardId, UUID requestId, UUID chatId) {
        this(staffId, staffRole, action, details, device, ipAddress);
        this.customerId = customerId;
        this.cardId = cardId;
        this.requestId = requestId;
        this.chatId = chatId;
    }

    public Long getId() { return id; }
    public UUID getStaffId() { return staffId; }
    public ActorRole getStaffRole() { return staffRole; }
    public String getAction() { return action; }
    public UUID getCustomerId() { return customerId; }
    public UUID getCardId() { return cardId; }
    public UUID getRequestId() { return requestId; }
    public UUID getChatId() { return chatId; }
    public String getDetails() { return details; }
    public String getDevice() { return device; }
    public String getIpAddress() { return ipAddress; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}