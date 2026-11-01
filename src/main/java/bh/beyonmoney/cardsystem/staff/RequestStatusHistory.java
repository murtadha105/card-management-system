package bh.beyonmoney.cardsystem.staff;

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
    private Long requestId;

    @Enumerated(EnumType.STRING)
    @Column(name = "old_status")
    private RequestStatus oldStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    private RequestStatus newStatus;

    @Column(name = "changed_by", nullable = false)
    private Long changedBy;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "changed_at", insertable = false, updatable = false)
    private LocalDateTime changedAt;

    protected RequestStatusHistory() { }

    public RequestStatusHistory(Long requestId, RequestStatus oldStatus, RequestStatus newStatus,
                                Long changedBy, String note) {
        this.requestId = requestId;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.changedBy = changedBy;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getRequestId() { return requestId; }
    public RequestStatus getOldStatus() { return oldStatus; }
    public RequestStatus getNewStatus() { return newStatus; }
    public Long getChangedBy() { return changedBy; }
    public String getNote() { return note; }
    public LocalDateTime getChangedAt() { return changedAt; }
}
