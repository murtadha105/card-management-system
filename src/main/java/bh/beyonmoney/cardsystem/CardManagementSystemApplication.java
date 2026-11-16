package bh.beyonmoney.cardsystem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CardManagementSystemApplication {
//test
    public static void main(String[] args) {
        // One clock for the whole system: Java and the database session both use Bahrain time (+03:00),
        // so times written by MySQL and times compared in Java always agree, on any server.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Bahrain"));
        SpringApplication.run(CardManagementSystemApplication.class, args);
    }

}
