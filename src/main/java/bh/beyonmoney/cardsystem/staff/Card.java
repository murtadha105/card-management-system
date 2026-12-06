package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "card")
public class Card {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "card_ref", nullable = false, length = 20, updatable = false)
    private String cardRef;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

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

    @Column(name = "daily_total_limit", updatable = false)
    private BigDecimal dailyTotalLimit;

    @Column(name = "counters_reset_at", insertable = false, updatable = false)
    private LocalDateTime countersResetAt;

    @Column(name = "expiry_date", nullable = false)
    private LocalDate expiryDate;

    @Column(name = "replaced_by_id")
    private UUID replacedById;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Card() { }

    /** A new active card (the replacement). The reference comes from the database default. */
    public Card(UUID customerId, UUID walletId, String first6, String last4, CardType cardType,
                BigDecimal dailyAtmLimit, LocalDate expiryDate) {
        this(customerId, walletId, first6, last4, cardType, dailyAtmLimit, null, expiryDate);
    }

    /** A replacement keeps both daily limits of the card it replaces (1,500 BHD total when none is given). */
    public Card(UUID customerId, UUID walletId, String first6, String last4, CardType cardType,
                BigDecimal dailyAtmLimit, BigDecimal dailyTotalLimit, LocalDate expiryDate) {
        this.dailyTotalLimit = dailyTotalLimit != null ? dailyTotalLimit : new BigDecimal("1500.000");
        this.customerId = customerId;
        this.walletId = walletId;
        this.first6 = first6;
        this.last4 = last4;
        this.cardType = cardType;
        this.status = CardStatus.ACTIVE;
        this.dailyAtmLimit = dailyAtmLimit;
        this.expiryDate = expiryDate;
    }

    @PrePersist
    private void assignReference() {
        if (cardRef == null) {
            cardRef = bh.beyonmoney.cardsystem.service.ReferenceGenerator.next("CRD-");
        }
    }

    public UUID getId() { return id; }
    public String getCardRef() { return cardRef; }
    public UUID getCustomerId() { return customerId; }
    public UUID getWalletId() { return walletId; }
    public String getFirst6() { return first6; }
    public String getLast4() { return last4; }
    public CardType getCardType() { return cardType; }
    public CardStatus getStatus() { return status; }
    public BigDecimal getDailyAtmLimit() { return dailyAtmLimit; }
    public BigDecimal getDailyTotalLimit() { return dailyTotalLimit; }
    public LocalDateTime getCountersResetAt() { return countersResetAt; }
    public LocalDate getExpiryDate() { return expiryDate; }
    public UUID getReplacedById() { return replacedById; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}