package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import bh.beyonmoney.cardsystem.config.UuidV7;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "access_request")
public class AccessRequest {

    @Id
    @UuidV7
    private UUID id;

    @Column(name = "staff_id", nullable = false)
    private UUID staffId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false)
    private AccessRequestType requestType;

    @Column(name = "requester_note", length = 255)
    private String requesterNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AccessRequestStatus status = AccessRequestStatus.PENDING;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "admin_note", length = 255)
    private String adminNote;

    @Column(name = "requested_at", insertable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    protected AccessRequest() { }

    public AccessRequest(UUID staffId, AccessRequestType requestType,String requesterNote) {
        this.staffId = staffId;
        this.requestType = requestType;
        this.requesterNote = requesterNote;
    }

    public UUID getId() { return id; }
    public UUID getStaffId() { return staffId; }
    public AccessRequestType getRequestType() { return requestType; }
    public AccessRequestStatus getStatus() { return status; }
    public UUID getDecidedBy() { return decidedBy; }
    public String getAdminNote() { return adminNote; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public String getRequesterNote() { return requesterNote; }

    public void decide(AccessRequestStatus newStatus, UUID adminId, String note) {
        this.status = newStatus;
        this.decidedBy = adminId;
        this.adminNote = note;
        this.decidedAt = LocalDateTime.now();
    }
}