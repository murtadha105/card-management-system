package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The demo quick login: during a demonstration the presenter presses the name of a staff member on the sign-in page
 * instead of typing an email and a password. It exists only when app.demo.quick-login is true (the default is false,
 * so the code is not even loaded), it accepts a request only from this computer, only for an active account, and
 * every use is written to the audit log. No password is shown or stored anywhere in the page.
 */
@Service
@ConditionalOnProperty(name = "app.demo.quick-login", havingValue = "true")
public class DemoLoginService {

    /** One button of the sign-in page. */
    public record Entry(String id, String name, String role) { }

    private static final Set<String> THIS_COMPUTER = Set.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1");

    private final StaffAccountRepository staff;
    private final UserDetailsService userDetails;
    private final AuditService audit;

    public DemoLoginService(StaffAccountRepository staff, UserDetailsService userDetails, AuditService audit) {
        this.staff = staff;
        this.userDetails = userDetails;
        this.audit = audit;
    }

    /** The active staff accounts, one button each. */
    public List<Entry> entries() {
        return staff.findAll().stream()
                .filter(s -> s.getStatus() == AccountStatus.ACTIVE)
                .sorted(Comparator.comparing((StaffAccount s) -> s.getRole().name()).thenComparing(StaffAccount::getFullName))
                .map(s -> new Entry(s.getId().toString(), s.getFullName(), s.getRole().getLabel()))
                .toList();
    }

    /** Signs in as the chosen account. Refused from any other computer and for an account that is not active. */
    public UserDetails loginAs(UUID id, String remoteAddress) {
        if (remoteAddress == null || !THIS_COMPUTER.contains(remoteAddress.trim())) {
            throw new IllegalArgumentException("The quick login works only on the computer that runs the system");
        }
        StaffAccount account = staff.findById(id).orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("This account is not active");
        }
        UserDetails user = userDetails.loadUserByUsername(account.getEmail());
        audit.logAs(account, AuditAction.LOGIN_SUCCESS, "Signed in with the demo quick login");
        return user;
    }
}
