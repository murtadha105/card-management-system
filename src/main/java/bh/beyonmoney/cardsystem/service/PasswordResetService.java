package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.EmailTokenRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TokenType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * "Forgot password" without the admin: the employee types the work email and the reset link
 * is mailed straight away. The caller always gets the same answer, so nobody can use this
 * to find out which emails have an account.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    /** A new link is not mailed while the previous one is younger than this. */
    private static final int WAIT_MINUTES = 2;

    private final StaffAccountRepository staff;
    private final EmailTokenRepository tokens;
    private final TokenService tokenService;
    private final MailService mailService;
    private final AuditService auditService;
    private final String baseUrl;

    public PasswordResetService(StaffAccountRepository staff,
                                EmailTokenRepository tokens,
                                TokenService tokenService,
                                MailService mailService,
                                AuditService auditService,
                                @Value("${app.base-url}") String baseUrl) {
        this.staff = staff;
        this.tokens = tokens;
        this.tokenService = tokenService;
        this.mailService = mailService;
        this.auditService = auditService;
        this.baseUrl = baseUrl;
    }

    /**
     * Mails a reset link when the email belongs to an ACTIVE account. Locked, disabled and
     * pending accounts get nothing: those go through the System Admin or the invite.
     */
    public void request(String email) {
        String cleanEmail = email == null ? "" : email.trim().toLowerCase();
        StaffAccount account = staff.findByEmail(cleanEmail).orElse(null);
        if (account == null || account.getStatus() != AccountStatus.ACTIVE) {
            return;
        }

        // A link made in the last WAIT_MINUTES expires later than this moment.
        LocalDateTime youngLinkExpiry = LocalDateTime.now()
                .plusMinutes(tokenService.resetValidityMinutes() - WAIT_MINUTES);
        if (tokens.existsByStaffIdAndTokenTypeAndUsedAtIsNullAndExpiresAtAfter(
                account.getId(), TokenType.RESET, youngLinkExpiry)) {
            return;
        }

        String token = tokenService.createToken(account.getId(), TokenType.RESET, account.getId());
        String link = baseUrl + "/set-password?token=" + token;
        try {
            mailService.send(account.getEmail(), "Reset your Card Management password",
                    "Hello " + account.getFullName() + ",\n\nA password reset was requested for your account.\n"
                            + "Choose a new password here (the link works once and expires in "
                            + tokenService.resetValidityMinutes() + " minutes):\n"
                            + link + "\n\n"
                            + "If you did not ask for this, ignore this email. Your password stays the same.\n");
            auditService.logAs(account, AuditAction.PASSWORD_RESET_REQUESTED,
                    "Reset link sent to " + account.getEmail());
        } catch (MailException e) {
            log.warn("Reset email to {} failed: {}", account.getEmail(), e.getMessage());
        }
    }
}
