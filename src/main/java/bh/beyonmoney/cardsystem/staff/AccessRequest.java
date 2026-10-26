package bh.beyonmoney.cardsystem.staff;

import bh.beyonmoney.cardsystem.config.RandomId;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "access_request")
public class AccessRequest {

    @Id
    @RandomId
    private Long id;

    @Column(name = "staff_id", nullable = false)
    private Long staffId;

    @Enumerated(EnumType.STRING)
    @Column(name = "request_type", nullable = false)
    private AccessRequestType requestType;

    @Column(name = "requester_note", length = 255)
    private String requesterNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AccessRequestStatus status = AccessRequestStatus.PENDING;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "admin_note", length = 255)
    private String adminNote;

    @Column(name = "requested_at", insertable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    protected AccessRequest() { }

    public AccessRequest(Long staffId, AccessRequestType requestType,String requesterNote) {
        this.staffId = staffId;
        this.requestType = requestType;
        this.requesterNote = requesterNote;
    }

    public Long getId() { return id; }
    public Long getStaffId() { return staffId; }
    public AccessRequestType getRequestType() { return requestType; }
    public AccessRequestStatus getStatus() { return status; }
    public Long getDecidedBy() { return decidedBy; }
    public String getAdminNote() { return adminNote; }
    public LocalDateTime getRequestedAt() { return requestedAt; }
    public LocalDateTime getDecidedAt() { return decidedAt; }
    public String getRequesterNote() { return requesterNote; }

    public void decide(AccessRequestStatus newStatus, Long adminId, String note) {
        this.status = newStatus;
        this.decidedBy = adminId;
        this.adminNote = note;
        this.decidedAt = LocalDateTime.now();
    }
}