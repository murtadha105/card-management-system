package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.AccessRequestRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccessRequest;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import bh.beyonmoney.cardsystem.staff.AccessRequestType;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TokenType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class AccessRequestService {

    private static final Logger log = LoggerFactory.getLogger(AccessRequestService.class);

    private final AccessRequestRepository requests;
    private final StaffAccountRepository staff;
    private final TokenService tokenService;
    private final MailService mailService;
    private final String baseUrl;
    private final LoginAttemptService loginAttemptService;
    private final StaffManagementService staffManagementService;
    private final AuditService auditService;

    public AccessRequestService(AccessRequestRepository requests,
                                StaffAccountRepository staff,
                                TokenService tokenService,
                                MailService mailService,
                                @Value("${app.base-url}") String baseUrl,
                                LoginAttemptService loginAttemptService,
                                StaffManagementService staffManagementService,
                                AuditService auditService) {
        this.auditService = auditService;
        this.requests = requests;
        this.staff = staff;
        this.tokenService = tokenService;
        this.mailService = mailService;
        this.baseUrl = baseUrl;
        this.loginAttemptService = loginAttemptService;
        this.staffManagementService = staffManagementService;
    }

    @Transactional
    public void submit(String email, AccessRequestType type, String note) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        String cleanNote = cleanNote(note);

        staff.findByEmail(cleanEmail).ifPresent(account -> {
            boolean alreadyPending = requests.existsByStaffIdAndRequestTypeAndStatus(
                    account.getId(), type, AccessRequestStatus.PENDING);
            if (!alreadyPending) {
                requests.save(new AccessRequest(account.getId(), type, cleanNote));
                auditService.logAs(account, AuditAction.ACCESS_REQUEST_SUBMITTED,
                        type + " request from " + account.getEmail());
            }
        });
    }

    @Transactional(readOnly = true)
    public List<AccessRequestView> listPending() {
        List<AccessRequestView> views = new ArrayList<>();
        for (AccessRequest r : requests.findByStatusOrderByRequestedAtAsc(AccessRequestStatus.PENDING)) {
            staff.findById(r.getStaffId()).ifPresent(s -> views.add(new AccessRequestView(
                    r.getId(),
                    s.getFullName(),
                    s.getEmail(),
                    s.getPhone(),
                    s.getRole().getLabel(),
                    r.getRequestType(),
                    r.getRequesterNote(),
                    describeReason(r, s),
                    s.getStatus().name(),
                    r.getRequestedAt().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm")),
                    null, null, null, null)));
        }
        return views;
    }
    @Transactional(readOnly = true)
    public List<AccessRequestView> listDecided(AccessRequestStatus status) {
        List<AccessRequestView> views = new ArrayList<>();
        DateTimeFormatter format = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
        for (AccessRequest r : requests.findByStatusOrderByDecidedAtDesc(status)) {
            staff.findById(r.getStaffId()).ifPresent(s -> {
                String decidedBy = r.getDecidedBy() == null ? "-"
                        : staff.findById(r.getDecidedBy()).map(StaffAccount::getFullName).orElse("Unknown");
                views.add(new AccessRequestView(
                        r.getId(),
                        s.getFullName(),
                        s.getEmail(),
                        s.getPhone(),
                        s.getRole().getLabel(),
                        r.getRequestType(),
                        r.getRequesterNote(),
                        null,
                        s.getStatus().name(),
                        r.getRequestedAt().format(format),
                        r.getStatus().name(),
                        decidedBy,
                        r.getDecidedAt() == null ? "" : r.getDecidedAt().format(format),
                        r.getAdminNote()));
            });
        }
        return views;
    }
    @Transactional(readOnly = true)
    public long countPending() {
        return requests.countByStatus(AccessRequestStatus.PENDING);
    }

    @Transactional
    public boolean approve(UUID requestId, String adminEmail, String adminNote, boolean sendLink) {
        AccessRequest request = findPending(requestId);
        requireOtherPerson(request, adminEmail);
        StaffAccount account = staff.findById(request.getStaffId()).orElseThrow();

        if (account.getStatus() == AccountStatus.PENDING) {
            throw new IllegalArgumentException(
                    "This account has not been activated yet. Use Resend invite in Staff accounts.");
        }
        if (account.getStatus() == AccountStatus.DISABLED) {
            throw new IllegalArgumentException("This account is disabled. Enable it first.");
        }

        UUID adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        boolean lockedRequest = request.getRequestType() == AccessRequestType.ACCOUNT_LOCKED;
        boolean noticeSent = true;

        if (lockedRequest) {
            loginAttemptService.unlock(account.getId());
        }
        if (!lockedRequest || sendLink) {
            sendResetLink(account, adminId);
        } else {
            noticeSent = sendNotice(account, "Your Card Management account is unlocked",
                    "Your account has been unlocked. You can sign in with your current password.\n"
                            + "If you do not remember it, use \"Forgot password?\" on the sign-in page.");
        }

        request.decide(AccessRequestStatus.APPROVED, adminId, cleanNote(adminNote));
        requests.save(request);
        auditService.logCurrentUser(AuditAction.ACCESS_REQUEST_APPROVED,
                "Request #" + request.getId() + " (" + request.getRequestType() + ") approved for "
                        + account.getEmail() + (!lockedRequest || sendLink ? ": reset link sent" : ": unlocked only"));
        return noticeSent;
    }

    @Transactional
    public boolean enableAndApprove(UUID requestId, String adminEmail, String adminNote) {
        AccessRequest request = findPending(requestId);
        requireOtherPerson(request, adminEmail);
        StaffAccount account = staff.findById(request.getStaffId()).orElseThrow();

        if (account.getStatus() != AccountStatus.DISABLED) {
            throw new IllegalArgumentException("Only disabled accounts can be enabled here");
        }

        UUID adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        staffManagementService.enable(account.getId());
        boolean noticeSent = sendNotice(account, "Your Card Management account is enabled",
                "Your account has been enabled again. You can sign in with your current password.\n"
                        + "If you do not remember it, use \"Forgot password?\" on the sign-in page.");

        request.decide(AccessRequestStatus.APPROVED, adminId, cleanNote(adminNote));
        requests.save(request);
        auditService.logCurrentUser(AuditAction.ACCESS_REQUEST_APPROVED,
                "Request #" + request.getId() + " (" + request.getRequestType() + ") approved for "
                        + account.getEmail() + ": account enabled");
        return noticeSent;
    }

    private void sendResetLink(StaffAccount account, UUID adminId) {
        String token = tokenService.createToken(account.getId(), TokenType.RESET, adminId);
        String link = baseUrl + "/set-password?token=" + token;
        try {
            mailService.send(account.getEmail(), "Reset your Card Management password",
                    "Hello " + account.getFullName() + ",\n\nYour request was approved.\n"
                            + "Choose a new password here (the link works once and expires in "
                            + tokenService.resetValidityMinutes() + " minutes):\n"
                            + link + "\n");
        } catch (MailException e) {
            log.warn("Reset email to {} failed: {}", account.getEmail(), e.getMessage());
            throw new IllegalArgumentException("The email could not be sent. The request stays pending.");
        }
    }

    private boolean sendNotice(StaffAccount account, String subject, String message)

    {
        try
        {
            mailService.send(account.getEmail(), subject,
                    "Hello " + account.getFullName() + ",\n\n" + message + "\n");
            return true;
        } catch (MailException e) {
          // warning::::

            log.warn("Notice to {} failed: {}", account.getEmail(), e.getMessage());
            return false;
        }
    }

    @Transactional
        public void reject(UUID requestId, String adminEmail, String adminNote) {
        AccessRequest request = findPending(requestId);
        requireOtherPerson(request, adminEmail);
        String note = cleanNote(adminNote);
        if (note == null) {
            throw new IllegalArgumentException("Enter a reason for rejecting the request");
        }

        UUID adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        request.decide(AccessRequestStatus.REJECTED, adminId, note);
        requests.save(request);
        auditService.logCurrentUser(AuditAction.ACCESS_REQUEST_REJECTED,
                "Request #" + request.getId() + " (" + request.getRequestType() + ") rejected: " + note);
    }

    private AccessRequest findPending(UUID id) {
        AccessRequest request = requests.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Request not found"));
        if (request.getStatus() != AccessRequestStatus.PENDING) {
            throw new IllegalArgumentException("This request was already decided");
        }
        return request;
    }

    /**
     * Maker-checker: nobody decides their own request. The database also refuses it (ck_access_not_self), but this check
     * comes first, before any email is sent or any account is changed, and gives the admin a clear message.
     */
    private void requireOtherPerson(AccessRequest request, String adminEmail) {
        UUID adminId = staff.findByEmail(adminEmail).orElseThrow().getId();
        if (adminId.equals(request.getStaffId())) {
            throw new IllegalArgumentException(
                    "You cannot decide your own request. Another System Admin must decide it.");
        }
    }

    private String cleanNote(String note) {
        if (note == null || note.trim().isEmpty()) {
            return null;
        }
        String trimmed = note.trim();
        return trimmed.length() > 255 ? trimmed.substring(0, 255) : trimmed;

    }

    private String describeReason(AccessRequest r, StaffAccount s) {

        if (s.getStatus() == AccountStatus.DISABLED) {
            return "Account is disabled. Enable it in Staff accounts first.";
        }
        if (s.getStatus() == AccountStatus.PENDING) {
            return "Account is not activated yet. Use Resend invite.";
        }
        if (r.getRequestType() == AccessRequestType.FORGOT_PASSWORD) {
            return "Forgot password";
        }
        if (s.getStatus() != AccountStatus.LOCKED || s.getFirstFailedAt() == null) {
            return "Account is already active. Close the request to notify the employee.";
        }
        return "Locked after " + s.getFailedAttempts() + " failed sign-in attempts, first at "
                + s.getFirstFailedAt().format(DateTimeFormatter.ofPattern("dd MMM HH:mm"));
    }
}
