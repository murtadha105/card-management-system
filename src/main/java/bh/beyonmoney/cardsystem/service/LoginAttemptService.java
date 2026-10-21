package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.AccountStatus;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;


import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
@Service
public class LoginAttemptService {
private final StaffAccountRepository repository;
public LoginAttemptService(StaffAccountRepository repository)
{

    this.repository = repository;
}
@Transactional
    public void recordFailure(String email)
    {
        repository.findByEmail(email).ifPresent(staff ->
                {
                    if (staff.getStatus() != AccountStatus.ACTIVE) {
                        return;
                    }
                    LocalDateTime now = LocalDateTime.now();
                    LocalDateTime first = staff.getFirstFailedAt();

                    if (first == null || first.plusHours(1).isBefore(now)) {
                        staff.setFirstFailedAt(now);
                        staff.setFailedAttempts(1);
                    } else {
                        staff.setFailedAttempts(staff.getFailedAttempts() + 1);
                    }

                    if (staff.getFailedAttempts() >= 3) {
                        staff.setStatus(AccountStatus.LOCKED);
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
        });
    }
    @Transactional
    public boolean unlock(Long id) {
        return repository.findById(id).map(staff -> {
            if (staff.getStatus() != AccountStatus.LOCKED) {
                return false;
            }
            staff.setStatus(AccountStatus.ACTIVE);
            staff.setFailedAttempts(0);
            staff.setFirstFailedAt(null);
            repository.save(staff);
            return true;
        }).orElse(false);
    }



}
