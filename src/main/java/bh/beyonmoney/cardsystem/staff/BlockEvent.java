package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** The record of one automatic block: which card, which rule, how many attempts, and who handles it. */
@Entity
@Table(name = "block_event")
public class BlockEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_code", nullable = false)
    private RuleCode ruleCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_category", nullable = false)
    private BlockReason reasonCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "routed_to", nullable = false)
    private RequestTeam routedTo;

    @Column(name = "trigger_tx_id")
    private UUID triggerTxId;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "total_amount")
    private BigDecimal totalAmount;

    @Column(name = "window_minutes", nullable = false)
    private int windowMinutes;

    @Column(name = "blocked_at", insertable = false, updatable = false)
    private LocalDateTime blockedAt;

    protected BlockEvent() { }

    public BlockEvent(UUID cardId, RuleCode ruleCode, BlockReason reasonCategory, RequestTeam routedTo,
                      UUID triggerTxId, int attemptCount, BigDecimal totalAmount, int windowMinutes) {
        this.cardId = cardId;
        this.ruleCode = ruleCode;
        this.reasonCategory = reasonCategory;
        this.routedTo = routedTo;
        this.triggerTxId = triggerTxId;
        this.attemptCount = attemptCount;
        this.totalAmount = totalAmount;
        this.windowMinutes = windowMinutes;
    }

    public Long getId() { return id; }
    public UUID getCardId() { return cardId; }
    public RuleCode getRuleCode() { return ruleCode; }
    public BlockReason getReasonCategory() { return reasonCategory; }
    public RequestTeam getRoutedTo() { return routedTo; }
    public UUID getTriggerTxId() { return triggerTxId; }
    public int getAttemptCount() { return attemptCount; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public int getWindowMinutes() { return windowMinutes; }
    public LocalDateTime getBlockedAt() { return blockedAt; }
}
