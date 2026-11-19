package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;

/** The demo quick login: only from this computer, only for active accounts, and every use is audited */
class DemoLoginTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }
    static String refusedWith(Runnable r) { try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    static StaffAccount staff(int n, String name, Role role, AccountStatus status) {
        StaffAccount s = mock(StaffAccount.class);
        when(s.getId()).thenReturn(uid(n)); when(s.getFullName()).thenReturn(name); when(s.getEmail()).thenReturn("u" + n + "@x.com");
        when(s.getRole()).thenReturn(role); when(s.getStatus()).thenReturn(status);
        return s;
    }

    @Test
    void everythingHolds() {
        StaffAccount ahmed = staff(1, "Ahmed", Role.SUPPORT_AGENT, AccountStatus.ACTIVE);
        StaffAccount yusuf = staff(2, "Yusuf", Role.OPERATIONS_MANAGER, AccountStatus.ACTIVE);
        StaffAccount locked = staff(3, "Locked", Role.CARDS_TEAM, AccountStatus.LOCKED);
        StaffAccount disabled = staff(4, "Disabled", Role.FRAUD_MANAGER, AccountStatus.DISABLED);
        StaffAccount pending = staff(5, "Pending", Role.SYSTEM_ADMIN, AccountStatus.PENDING);
        StaffAccountRepository repo = mock(StaffAccountRepository.class);
        when(repo.findAll()).thenReturn(List.of(ahmed, yusuf, locked, disabled, pending));
        for (StaffAccount s : List.of(ahmed, yusuf, locked, disabled, pending)) { when(repo.findById(s.getId())).thenReturn(Optional.of(s)); }
        UserDetailsService details = mock(UserDetailsService.class);
        UserDetails user = mock(UserDetails.class);
        when(details.loadUserByUsername(anyString())).thenReturn(user);
        AuditService audit = mock(AuditService.class);
        DemoLoginService service = new DemoLoginService(repo, details, audit);

        check("the list shows only the active accounts", service.entries().size() == 2
                && service.entries().stream().noneMatch(e -> e.name().equals("Locked") || e.name().equals("Disabled") || e.name().equals("Pending")));

        for (String ok : new String[]{"127.0.0.1", "::1", "0:0:0:0:0:0:0:1"}) {
            check("a request from this computer (" + ok + ") is accepted", refusedWith(() -> service.loginAs(uid(1), ok)) == null);
        }
        for (String bad : new String[]{"192.168.1.20", "10.0.0.5", "8.8.8.8", "", null}) {
            check("a request from " + bad + " is refused", refusedWith(() -> service.loginAs(uid(1), bad)) != null);
        }
        check("an active account gets its user details", service.loginAs(uid(2), "127.0.0.1") == user);
        for (StaffAccount s : List.of(locked, disabled, pending)) {
            check("the account " + s.getFullName() + " is refused", refusedWith(() -> service.loginAs(s.getId(), "127.0.0.1")) != null);
        }
        check("an unknown account is refused", refusedWith(() -> service.loginAs(uid(99), "127.0.0.1")) != null);

        verify(audit, never()).logAs(eq(locked), any(AuditAction.class), anyString());
        verify(audit, times(4)).logAs(any(StaffAccount.class), eq(AuditAction.LOGIN_SUCCESS), org.mockito.ArgumentMatchers.contains("demo"));
        check("every accepted quick login is written to the audit log", true);
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
