package bh.beyonmoney.cardsystem.config;


import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.StaffAccountRepository;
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
    String testPassword = "Test@12345";
    private void createUser(String name,String email,Role role)
    {
        repository.save(new StaffAccount(name,email,encoder.encode("Test@12345"),role));
    }
   @Override
   public void run(String ... args) {
        if(repository.count() > 0)
        {
            return;
        }
       createUser("Ahmed Al Hasan",  "ahmed.agent@example.com",   Role.SUPPORT_AGENT);
       createUser("Khalid Al Hasan", "khalid.cards@example.com",  Role.CARDS_TEAM);
       createUser("Fatima Al Hasan", "fatima.fraud@example.com",  Role.FRAUD_MANAGER);
       createUser("Yusuf Al Hasan",  "yusuf.ops@example.com",     Role.OPERATIONS_MANAGER);
       createUser("Mariam Al Hasan", "mariam.admin@example.com",  Role.SYSTEM_ADMIN);
   }


}
