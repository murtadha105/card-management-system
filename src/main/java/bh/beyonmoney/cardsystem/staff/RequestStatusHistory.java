package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One step in the life of a request: who moved it from which status to which, when, and a short note. */
@Entity
@Table(name = "request_status_history")
public class RequestStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status")
    private RequestStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    private RequestStatus newStatus;

    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "changed_at", insertable = false, updatable = false)
    private LocalDateTime changedAt;

    protected RequestStatusHistory() { }

    public RequestStatusHistory(UUID requestId, RequestStatus oldStatus, RequestStatus newStatus,
                                UUID changedBy, String note) {
        this.requestId = requestId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changedBy = changedBy;
        this.note = note;
    }

    public Long getId() { return id; }
    public UUID getRequestId() { return requestId; }
    public RequestStatus getOldStatus() { return oldStatus; }
    public RequestStatus getNewStatus() { return newStatus; }
    public UUID getChangedBy() { return changedBy; }
    public String getNote() { return note; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
