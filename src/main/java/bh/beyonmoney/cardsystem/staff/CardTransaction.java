package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.RandomId;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "card_transaction")
public class CardTransaction {

    @Id
    @RandomId
    private Long id;

    @Column(name = "card_id", nullable = false)
    private Long cardId;

    @Column(name = "tx_reference", nullable = false, length = 30)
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
    private Long relatedTxId;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected CardTransaction() { }

    public Long getId() { return id; }
    public Long getCardId() { return cardId; }
    public String getTxReference() { return txReference; }
    public TxType getTxType() { return txType; }
    public BigDecimal getAmount() { return amount; }
    public TxStatus getStatus() { return status; }
    public String getMerchant() { return merchant; }
    public String getTerminalId() { return terminalId; }
    public Long getRelatedTxId() { return relatedTxId; }
    public LocalDateTime getOccurredAt() { return occurredAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}