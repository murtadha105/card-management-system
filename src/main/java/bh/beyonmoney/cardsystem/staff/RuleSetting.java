package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "rule_setting")
public class RuleSetting {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name ="rule_code",nullable = false)
    private RuleCode ruleCode;


    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "attempt_limit", nullable = false)
    private int attemptLimit;

    @Column(name = "window_minutes", nullable = false)
    private int windowMinutes;

    @Column(name = "amount_percent")
    private BigDecimal amountPercent;

    @Column(name = "updated_by")
    private UUID updatedBy;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected RuleSetting() { }

    public Long getId() { return id; }
    public RuleCode getRuleCode() { return ruleCode; }
    public boolean isActive() { return active; }
    public int getAttemptLimit() { return attemptLimit; }
    public int getWindowMinutes() { return windowMinutes; }
    public BigDecimal getAmountPercent() { return amountPercent; }
    public UUID getUpdatedBy() { return updatedBy; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    public void setActive(boolean active) { this.active = active; }
    public void setAttemptLimit(int attemptLimit) { this.attemptLimit = attemptLimit; }
    public void setWindowMinutes(int windowMinutes) { this.windowMinutes = windowMinutes; }
    public void setAmountPercent(BigDecimal amountPercent) { this.amountPercent = amountPercent; }
    public void setUpdatedBy(UUID updatedBy) { this.updatedBy = updatedBy; }
}

