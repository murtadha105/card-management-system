package bh.beyonmoney.cardsystem;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CardManagementSystemApplication {
//test
    public static void main(String[] args) {
        SpringApplication.run(CardManagementSystemApplication.class, args);
    }

}
