package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Immutable
@Table(name = "customer")
public class Customer {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "customer_ref", nullable = false, length = 12)
    private String customerRef;

    @Column(name = "cpr", nullable = false, length = 9)
    private String cpr;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

    @Column(name = "email", nullable = false, length = 150)
    private String email;

    @Column(name = "mobile", nullable = false, length = 20)
    private String mobile;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Customer() { }

    @PrePersist
    private void assignReference() {
        if (customerRef == null) {
            customerRef = bh.beyonmoney.cardsystem.service.ReferenceGenerator.nextCustomerRef();
        }
    }

    public UUID getId() { return id; }
    public String getCustomerRef() { return customerRef; }
    public String getCpr() { return cpr; }
    public String getFullName() { return fullName; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getAddress() { return address; }
    public String getEmail() { return email; }
    public String getMobile() { return mobile; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}