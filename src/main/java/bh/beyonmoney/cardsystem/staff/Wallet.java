package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "wallet")
public class Wallet {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "wallet_ref", nullable = false, length = 30)
    private String walletRef;

    @Column(name = "balance", nullable = false)
    private BigDecimal balance;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Wallet() { }

    @PrePersist
    private void assignReference() {
        if (walletRef == null) {
            walletRef = bh.beyonmoney.cardsystem.service.ReferenceGenerator.next("WLT-");
        }
    }

    public UUID getId() { return id; }
    public UUID getCustomerId() { return customerId; }
    public String getWalletRef() { return walletRef; }
    public BigDecimal getBalance() { return balance; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}