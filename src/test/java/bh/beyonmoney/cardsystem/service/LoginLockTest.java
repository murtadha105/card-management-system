package bh.beyonmoney.cardsystem.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The account lock after repeated wrong passwords (FR1). */
class LoginLockTest {

    private final AtomicInteger attempts = new AtomicInteger();
    private final AtomicReference<LocalDateTime> first = new AtomicReference<>();
    private final AtomicReference<AccountStatus> status = new AtomicReference<>(AccountStatus.ACTIVE);

    private LoginAttemptService service() {
        StaffAccount staff = mock(StaffAccount.class);
        when(staff.getStatus()).thenAnswer(i -> status.get());
        when(staff.getFailedAttempts()).thenAnswer(i -> attempts.get());
        when(staff.getFirstFailedAt()).thenAnswer(i -> first.get());
        org.mockito.Mockito.doAnswer(i -> { attempts.set(i.getArgument(0)); return null; })
                .when(staff).setFailedAttempts(anyInt());
        org.mockito.Mockito.doAnswer(i -> { first.set(i.getArgument(0)); return null; })
                .when(staff).setFirstFailedAt(org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.doAnswer(i -> { status.set(i.getArgument(0)); return null; })
                .when(staff).setStatus(org.mockito.ArgumentMatchers.any());
        StaffAccountRepository repository = mock(StaffAccountRepository.class);
        when(repository.findByEmail("a@x")).thenReturn(Optional.of(staff));
        SettingsService settings = mock(SettingsService.class);
        when(settings.intValue(anyString(), anyInt())).thenAnswer(i -> i.getArgument(1));
        return new LoginAttemptService(repository, mock(AuditService.class), settings);
    }

    @Test
    @DisplayName("The third wrong password within an hour locks the account, the second does not")
    void thirdFailureLocks() {
        LoginAttemptService service = service();
        service.recordFailure("a@x");
        service.recordFailure("a@x");
        assertEquals(AccountStatus.ACTIVE, status.get());
        service.recordFailure("a@x");
        assertEquals(AccountStatus.LOCKED, status.get());
    }

    @Test
    @DisplayName("Failures older than an hour are not counted")
    void oldFailuresStartAgain() {
        LoginAttemptService service = service();
        attempts.set(2);
        first.set(LocalDateTime.now().minusMinutes(61));
        service.recordFailure("a@x");
        assertEquals(1, attempts.get());
        assertEquals(AccountStatus.ACTIVE, status.get());
    }
}
