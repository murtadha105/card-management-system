package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;
import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity
@Table(name= "staff_account")
public class StaffAccount {

    @Id
    @UuidV7
    private UUID id;


@Column(name = "full_name",nullable = false,length = 100)
    private String fullName;
@Column(name = "email",nullable = false,length = 150,unique = true)
    private String email;
    @Column(name = "phone", length = 20)
    private String phone;
@Column(name = "password_hash",nullable = false,length = 255)
    private String passwordHash;
    //here to make the index instead od numbers so it will bw the like support_agent , cards ....
    @Enumerated(EnumType.STRING)
    @Column(name = "role",nullable = false)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status",nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @Column(name ="failed_attempts",nullable = false)
    private int failedAttempts;

    @Column(name ="first_failed_at")
    private LocalDateTime firstFailedAt;

    @Column(name ="created_at",insertable = false,updatable = false)
    private LocalDateTime createdAt;

protected StaffAccount(){}
//FIRST CONSTRUCTOR
    public StaffAccount(String fullName, String email, String passwordHash, Role role) {
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public AccountStatus getStatus() {
        return status;
    }

    public void setStatus(AccountStatus status) {
        this.status = status;
    }

    public int getFailedAttempts() {
        return failedAttempts;
    }

    public void setFailedAttempts(int failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    public LocalDateTime getFirstFailedAt() {
        return firstFailedAt;
    }

    public void setFirstFailedAt(LocalDateTime firstFailedAt) {
        this.firstFailedAt = firstFailedAt;
    }
    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }
    // only getters for the Id and created_at ok


    public UUID getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}

