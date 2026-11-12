package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.RequestStatusHistoryRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestStatusHistory;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Writes and reads the timeline of a request (who did what, when, and the note they left). */
@Service
public class RequestHistoryService {

    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd MMM HH:mm");

    private final RequestStatusHistoryRepository historyRepository;
    private final StaffAccountRepository staffRepository;

    public RequestHistoryService(RequestStatusHistoryRepository historyRepository,
                                 StaffAccountRepository staffRepository) {
        this.historyRepository = historyRepository;
        this.staffRepository = staffRepository;
    }

    /** Joins the transaction of the caller, so the step is saved together with the change itself. */
    @Transactional
    public void record(UUID requestId, RequestStatus from, RequestStatus to, UUID staffId, String note) {
        String clean = note == null ? null : (note.length() > 255 ? note.substring(0, 255) : note);
        historyRepository.save(new RequestStatusHistory(requestId, from, to, staffId, clean));
    }

    /** The moment the request was last opened for review, or null when the history does not say. */
    @Transactional(readOnly = true)
    public java.time.LocalDateTime lastOpenedAt(UUID requestId) {
        return historyRepository.findByRequestIdInAndNewStatus(List.of(requestId), RequestStatus.IN_REVIEW).stream()
                .map(RequestStatusHistory::getChangedAt)
                .filter(java.util.Objects::nonNull)
                .max(java.util.Comparator.naturalOrder())
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(CardRequest request) {
        List<TimelineEntry> entries = new ArrayList<>();
        List<RequestStatusHistory> steps = historyRepository.findByRequestIdOrderByChangedAtAscIdAsc(request.getId());

        if (steps.isEmpty()) {
            // Requests made before the timeline existed: show what the request itself remembers.
            entries.add(new TimelineEntry(
                    request.getCreatedAt() == null ? "" : request.getCreatedAt().format(FORMAT),
                    RequestStatus.PENDING.name(), nameOf(request.getCreatedBy()), "Request created"));
            if (request.getDecidedAt() != null) {
                entries.add(new TimelineEntry(request.getDecidedAt().format(FORMAT),
                        request.getStatus().name(), nameOf(request.getDecidedBy()),
                        request.getDecisionReason() == null ? "" : request.getDecisionReason()));
            }
            return entries;
        }

        for (RequestStatusHistory step : steps) {
            entries.add(new TimelineEntry(
                    step.getChangedAt() == null ? "" : step.getChangedAt().format(FORMAT),
                    step.getNewStatus().name(),
                    nameOf(step.getChangedBy()),
                    step.getNote() == null ? "" : step.getNote()));
        }
        return entries;
    }

    private String nameOf(UUID staffId) {
        if (staffId == null) {
            return "";
        }
        return staffRepository.findById(staffId).map(StaffAccount::getFullName).orElse("Staff");
    }
}
