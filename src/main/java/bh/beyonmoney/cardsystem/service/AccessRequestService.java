package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.AccessRequestRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccessRequest;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import bh.beyonmoney.cardsystem.staff.AccessRequestType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessRequestService {

    private final AccessRequestRepository requests;
    private final StaffAccountRepository staff;

    public AccessRequestService(AccessRequestRepository requests, StaffAccountRepository staff) {
        this.requests = requests;
        this.staff = staff;
    }


    @Transactional
    public void submit(String email, AccessRequestType type, String note) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        String cleanNote = note == null ? null : note.trim();
        if (cleanNote != null && cleanNote.isEmpty()) {
            cleanNote = null;
        }
        if (cleanNote != null && cleanNote.length() > 255) {
            cleanNote = cleanNote.substring(0, 255);
        }
        final String finalNote = cleanNote;

        staff.findByEmail(cleanEmail).ifPresent(account -> {
            boolean alreadyPending = requests.existsByStaffIdAndRequestTypeAndStatus(
                    account.getId(), type, AccessRequestStatus.PENDING);
            if (!alreadyPending) {
                requests.save(new AccessRequest(account.getId(), type, finalNote));
            }
        });
    }
    
}