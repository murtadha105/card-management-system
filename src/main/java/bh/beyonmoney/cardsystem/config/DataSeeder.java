package bh.beyonmoney.cardsystem.config;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component //to register this class in spring
public class DataSeeder implements CommandLineRunner {

    private final StaffAccountRepository repository;
    private final PasswordEncoder encoder;

    public DataSeeder(StaffAccountRepository repository, PasswordEncoder encoder) {
        this.repository = repository;
        this.encoder = encoder;
    }

    private void createUser(String name, String email, String phone, Role role) {
        StaffAccount staff = new StaffAccount(name, email, encoder.encode("Test@12345"), role);
        staff.setPhone(phone);
        repository.save(staff);
    }

    @Override
    public void run(String... args) {
        if (repository.count() > 0) {
            return;
        }
        createUser("Ahmed Al Hasan",  "ahmed.agent@example.com",  "33000001", Role.SUPPORT_AGENT);
        createUser("Khalid Al Hasan", "khalid.cards@example.com", "33000002", Role.CARDS_TEAM);
        createUser("Fatima Al Hasan", "fatima.fraud@example.com", "33000003", Role.FRAUD_MANAGER);
        createUser("Yusuf Al Hasan",  "yusuf.ops@example.com",    "33000004", Role.OPERATIONS_MANAGER);
        createUser("Mariam Al Hasan", "mariam.admin@example.com", "33000005", Role.SYSTEM_ADMIN);
    }
}
