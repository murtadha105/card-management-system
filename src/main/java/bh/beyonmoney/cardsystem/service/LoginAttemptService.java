package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.ActorRole;
import bh.beyonmoney.cardsystem.staff.AuditAction;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;


import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
@Service
public class LoginAttemptService {
private final StaffAccountRepository repository;
private final AuditService auditService;
private final SettingsService settingsService;
public LoginAttemptService(StaffAccountRepository repository, AuditService auditService,
                           SettingsService settingsService)
{

    this.repository = repository;
    this.auditService = auditService;
    this.settingsService = settingsService;
}
@Transactional
    public void recordFailure(String email)
    {
        repository.findByEmail(email).ifPresent(staff ->
                {
                    if (staff.getStatus() != AccountStatus.ACTIVE) {
                        return;
                    }
                    int maxAttempts = settingsService.intValue("login_lock_attempts", 3);
                    int windowMinutes = settingsService.intValue("login_lock_minutes", 60);
                    LocalDateTime now = LocalDateTime.now();
                    LocalDateTime first = staff.getFirstFailedAt();

                    if (first == null || first.plusMinutes(windowMinutes).isBefore(now)) {
                        staff.setFirstFailedAt(now);
                        staff.setFailedAttempts(1);

                  } else {
        staff.setFailedAttempts(staff.getFailedAttempts() + 1);
    }

        auditService.logAs(staff, AuditAction.LOGIN_FAILED,
                "Wrong password, attempt " + staff.getFailedAttempts() + " of " + maxAttempts);

                    if (staff.getFailedAttempts() >= maxAttempts) {
                        staff.setStatus(AccountStatus.LOCKED);
                        auditService.log(null, ActorRole.SYSTEM, AuditAction.ACCOUNT_LOCKED,
                                "Locked " + staff.getEmail() + " after " + maxAttempts
                                        + " failed sign-ins within " + windowMinutes + " minutes");
                    }
                    repository.save(staff);
                });

    }
    @Transactional
    public void recordSuccess(String email) {
        repository.findByEmail(email).ifPresent(staff -> {
            staff.setFailedAttempts(0);
            staff.setFirstFailedAt(null);
            repository.save(staff);

            auditService.logAs(staff, AuditAction.LOGIN_SUCCESS, "Signed in");

        });
    }
    @Transactional
    public boolean unlock(UUID id) {
        return repository.findById(id).map(staff -> {
            if (staff.getStatus() != AccountStatus.LOCKED) {
                return false;
            }
            staff.setStatus(AccountStatus.ACTIVE);
            staff.setFailedAttempts(0);
            staff.setFirstFailedAt(null);
            repository.save(staff);
            auditService.logCurrentUser(AuditAction.ACCOUNT_UNLOCKED, "Unlocked " + staff.getEmail());
            return true;
        }).orElse(false);
    }



}
