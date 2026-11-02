package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.RandomId;
import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Money taken from the wallet that did not reach the merchant. It stays on hold until the processor
 * returns it (RELEASED) or, when it does not, until the Cards team refunds it (REFUNDED).
 * The status and the dates change through conditional updates in HeldPaymentRepository, not through setters.
 */
@Entity
@Table(name = "held_payment")
public class HeldPayment {

    @Id
    @RandomId
    private Long id;

    @Column(name = "transaction_id", nullable = false)
    private Long transactionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private HeldPaymentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "processor_outcome", nullable = false)
    private ProcessorOutcome processorOutcome;

    @Column(name = "held_at", insertable = false, updatable = false)
    private LocalDateTime heldAt;

    @Column(name = "release_due_at", nullable = false)
    private LocalDateTime releaseDueAt;

    @Column(name = "released_at", insertable = false, updatable = false)
    private LocalDateTime releasedAt;

    @Column(name = "refund_tx_id", insertable = false, updatable = false)
    private Long refundTxId;

    protected HeldPayment() { }

    public HeldPayment(Long transactionId, ProcessorOutcome processorOutcome, LocalDateTime releaseDueAt) {
        this.transactionId = transactionId;
        this.status = HeldPaymentStatus.HOLD;
        this.processorOutcome = processorOutcome;
        this.releaseDueAt = releaseDueAt;
    }

    public Long getId() { return id; }
    public Long getTransactionId() { return transactionId; }
    public HeldPaymentStatus getStatus() { return status; }
    public ProcessorOutcome getProcessorOutcome() { return processorOutcome; }
    public LocalDateTime getHeldAt() { return heldAt; }
    public LocalDateTime getReleaseDueAt() { return releaseDueAt; }
    public LocalDateTime getReleasedAt() { return releasedAt; }
    public Long getRefundTxId() { return refundTxId; }
}
