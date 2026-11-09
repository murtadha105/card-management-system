package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "request")
public class CardRequest {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "request_no", nullable = false, length = 20, updatable = false)
    private String requestNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false)
    private RequestType requestType;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_team", nullable = false)
    private RequestTeam ownerTeam;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private RequestStatus status = RequestStatus.PENDING;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_category")
    private ReplaceReason reasonCategory;

    /** Only a refund request points at a held payment. */
    @Column(name = "held_payment_id")
    private UUID heldPaymentId;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CardRequest() { }

    public CardRequest(RequestType requestType, UUID cardId, UUID customerId, UUID chatId,
                       RequestTeam ownerTeam, String reason, ReplaceReason reasonCategory, UUID createdBy) {
        this.requestType = requestType;
        this.cardId = cardId;
        this.customerId = customerId;
        this.chatId = chatId;
        this.ownerTeam = ownerTeam;
        this.reason = reason;
        this.reasonCategory = reasonCategory;
        this.createdBy = createdBy;
    }

    /** A request to refund a held payment that the processor did not return. It always goes to the Cards team. */
    public static CardRequest forRefund(UUID cardId, UUID customerId, UUID chatId, String reason,
                                        UUID createdBy, UUID heldPaymentId) {
        CardRequest request = new CardRequest(RequestType.REFUND, cardId, customerId, chatId,
                RequestTeam.CARDS_TEAM, reason, null, createdBy);
        request.heldPaymentId = heldPaymentId;
        return request;
    }

    @PrePersist
    private void assignReference() {
        if (requestNo == null) {
            requestNo = bh.beyonmoney.cardsystem.service.ReferenceGenerator.next("REQ-");
        }
    }

    public UUID getId() { return id; }
    public UUID getHeldPaymentId() { return heldPaymentId; }
    public String getRequestNo() { return requestNo; }
    public RequestType getRequestType() { return requestType; }
    public UUID getCardId() { return cardId; }
    public UUID getCustomerId() { return customerId; }
    public UUID getChatId() { return chatId; }
    public RequestTeam getOwnerTeam() { return ownerTeam; }
    public RequestStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public ReplaceReason getReasonCategory() { return reasonCategory; }
    public UUID getCreatedBy() { return createdBy; }
    public UUID getDecidedBy() { return decidedBy; }
    public String getDecisionReason() { return decisionReason; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}