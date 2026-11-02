package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.RandomId;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.time.LocalDateTime;

@Entity
@Table(name = "request")
public class CardRequest {

    @Id
    @RandomId
    private Long id;

    @Generated(event = EventType.INSERT)
    @Column(name = "request_no", nullable = false, length = 20, insertable = false, updatable = false)
    private String requestNo;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false)
    private RequestType requestType;

    @Column(name = "card_id", nullable = false)
    private Long cardId;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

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
    private Long heldPaymentId;

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "decision_reason", length = 500)
    private String decisionReason;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CardRequest() { }

    public CardRequest(RequestType requestType, Long cardId, Long customerId, Long chatId,
                       RequestTeam ownerTeam, String reason, ReplaceReason reasonCategory, Long createdBy) {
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
    public static CardRequest forRefund(Long cardId, Long customerId, Long chatId, String reason,
                                        Long createdBy, Long heldPaymentId) {
        CardRequest request = new CardRequest(RequestType.REFUND, cardId, customerId, chatId,
                RequestTeam.CARDS_TEAM, reason, null, createdBy);
        request.heldPaymentId = heldPaymentId;
        return request;
    }

    public Long getId() { return id; }
    public Long getHeldPaymentId() { return heldPaymentId; }
    public String getRequestNo() { return requestNo; }
    public RequestType getRequestType() { return requestType; }
    public Long getCardId() { return cardId; }
    public Long getCustomerId() { return customerId; }
    public Long getChatId() { return chatId; }
    public RequestTeam getOwnerTeam() { return ownerTeam; }
    public RequestStatus getStatus() { return status; }
    public String getReason() { return reason; }
    public ReplaceReason getReasonCategory() { return reasonCategory; }
    public Long getCreatedBy() { return createdBy; }
    public Long getDecidedBy() { return decidedBy; }
    public String getDecisionReason() { return decisionReason; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}