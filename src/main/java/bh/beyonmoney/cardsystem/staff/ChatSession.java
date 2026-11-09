package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_session")
public class ChatSession {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "chat_number", nullable = false, length = 30, updatable = false)
    private String chatNumber;

    @Column(name = "customer_id")
    private UUID customerId;

    @Column(name = "typed_name", nullable = false, length = 100)
    private String typedName;

    @Column(name = "typed_cpr", nullable = false, length = 9)
    private String typedCpr;

    @Column(name = "typed_phone", nullable = false, length = 20)
    private String typedPhone;

    @Column(name = "topic", length = 60)
    private String topic;

    @Column(name = "record_found", nullable = false)
    private boolean recordFound;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ChatStatus status = ChatStatus.WAITING;

    @Column(name = "agent_id")
    private UUID agentId;

    @Column(name = "started_at", insertable = false, updatable = false)
    private LocalDateTime startedAt;

    /** The fingerprint (SHA-256) of the secret key given to the customer's browser. The key itself is never stored. */
    @Column(name = "access_key_hash", length = 64)
    private String accessKeyHash;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "ended_at")
    private LocalDateTime endedAt;

    protected ChatSession() { }

    public ChatSession(UUID customerId, String typedName, String typedCpr, String typedPhone, String topic) {
        this.customerId = customerId;
        this.typedName = typedName;
        this.typedCpr = typedCpr;
        this.typedPhone = typedPhone;
        this.topic = topic;
        this.recordFound = customerId != null;
    }

    public String getAccessKeyHash() { return accessKeyHash; }
    public void setAccessKeyHash(String accessKeyHash) { this.accessKeyHash = accessKeyHash; }

    @PrePersist
    private void assignReference() {
        if (chatNumber == null) {
            chatNumber = bh.beyonmoney.cardsystem.service.ReferenceGenerator.next("CHT-");
        }
    }

    public UUID getId() { return id; }
    public String getChatNumber() { return chatNumber; }
    public UUID getCustomerId() { return customerId; }
    public String getTypedName() { return typedName; }
    public String getTypedCpr() { return typedCpr; }
    public String getTypedPhone() { return typedPhone; }
    public String getTopic() { return topic; }
    public boolean isRecordFound() { return recordFound; }
    public ChatStatus getStatus() { return status; }
    public UUID getAgentId() { return agentId; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getAcceptedAt() { return acceptedAt; }
    public LocalDateTime getEndedAt() { return endedAt; }
}