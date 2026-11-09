package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "card_transaction")
public class CardTransaction {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @Column(name = "tx_reference", nullable = false, length = 30, updatable = false)
    private String txReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "tx_type", nullable = false)
    private TxType txType;

    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private TxStatus status;

    @Column(name = "merchant", length = 100)
    private String merchant;

    @Column(name = "terminal_id", length = 30)
    private String terminalId;

    @Column(name = "related_tx_id")
    private UUID relatedTxId;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CardTransaction() { }

    /** A successful transaction made by the system itself (for example the replacement fee). */
    public CardTransaction(UUID cardId, TxType txType, BigDecimal amount, String merchant, LocalDateTime occurredAt) {
        this.cardId = cardId;
        this.txType = txType;
        this.amount = amount;
        this.status = TxStatus.SUCCESSFUL;
        this.merchant = merchant;
        this.occurredAt = occurredAt;
    }

    /** A successful ATM transaction (a withdrawal at an ATM terminal). */
    public CardTransaction(UUID cardId, TxType txType, BigDecimal amount, String merchant,
                           String terminalId, LocalDateTime occurredAt) {
        this(cardId, txType, amount, merchant, occurredAt);
        this.terminalId = terminalId;
    }

    /** A purchase that left the wallet but has not reached the merchant (see HeldPayment). */
    public static CardTransaction heldPurchase(UUID cardId, BigDecimal amount, String merchant,
                                               LocalDateTime occurredAt) {
        CardTransaction held = new CardTransaction(cardId, TxType.PURCHASE, amount, merchant, occurredAt);
        held.status = TxStatus.HOLD;
        return held;
    }

    /** An ATM withdrawal that was refused, so no money left the wallet. Kept for the Fraud team. */
    public static CardTransaction declinedWithdrawal(UUID cardId, BigDecimal amount, String merchant,
                                                     String terminalId, LocalDateTime occurredAt) {
        CardTransaction declined = new CardTransaction(cardId, TxType.ATM_WITHDRAWAL, amount, merchant,
                terminalId, occurredAt);
        declined.status = TxStatus.DECLINED;
        return declined;
    }

    /** The money coming back to the wallet for an earlier transaction. */
    public static CardTransaction refundOf(CardTransaction original, LocalDateTime occurredAt) {
        CardTransaction refund = new CardTransaction(original.cardId, TxType.REFUND, original.amount,
                original.merchant, occurredAt);
        refund.relatedTxId = original.id;
        return refund;
    }

    @PrePersist
    private void assignReference() {
        if (txReference == null) {
            txReference = bh.beyonmoney.cardsystem.service.ReferenceGenerator.next("TXN-");
        }
    }

    public UUID getId() { return id; }
    public UUID getCardId() { return cardId; }
    public String getTxReference() { return txReference; }
    public TxType getTxType() { return txType; }
    public BigDecimal getAmount() { return amount; }
    public TxStatus getStatus() { return status; }
    public String getMerchant() { return merchant; }
    public String getTerminalId() { return terminalId; }
    public UUID getRelatedTxId() { return relatedTxId; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}