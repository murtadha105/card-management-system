package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.RandomId;
import jakarta.persistence.*;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "card")
public class Card {

    @Id
    @RandomId
    private Long id;

    @Generated(event = EventType.INSERT)
    @Column(name = "card_ref", nullable = false, length = 20, insertable = false, updatable = false)
    private String cardRef;

    @Column(name = "customer_id", nullable = false)
    private Long customerId;

    @Column(name = "wallet_id", nullable = false)
    private Long walletId;

    @Column(name = "first6", nullable = false, length = 6)
    private String first6;

    @Column(name = "last4", nullable = false, length = 4)
    private String last4;

    @Enumerated(EnumType.STRING)
    @Column(name = "card_type", nullable = false)
    private CardType cardType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private CardStatus status;

    @Column(name = "daily_atm_limit", nullable = false)
    private BigDecimal dailyAtmLimit;

    @Column(name = "daily_total_limit", insertable = false, updatable = false)
    private BigDecimal dailyTotalLimit;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "replaced_by_id")
    private Long replacedById;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Card() { }

    /** A new active card (the replacement). The reference comes from the database default. */
    public Card(Long customerId, Long walletId, String first6, String last4, CardType cardType,
                BigDecimal dailyAtmLimit, LocalDate expiryDate) {
        this.customerId = customerId;
        this.walletId = walletId;
        this.first6 = first6;
        this.last4 = last4;
        this.cardType = cardType;
        this.status = CardStatus.ACTIVE;
        this.dailyAtmLimit = dailyAtmLimit;
        this.expiryDate = expiryDate;
    }

    public Long getId() { return id; }
    public String getCardRef() { return cardRef; }
    public Long getCustomerId() { return customerId; }
    public Long getWalletId() { return walletId; }
    public String getFirst6() { return first6; }
    public String getLast4() { return last4; }
    public CardType getCardType() { return cardType; }
    public CardStatus getStatus() { return status; }
    public BigDecimal getDailyAtmLimit() { return dailyAtmLimit; }
    public BigDecimal getDailyTotalLimit() { return dailyTotalLimit; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public Long getReplacedById() { return replacedById; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}