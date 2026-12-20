package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.service.AtmService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Rule R2 with two withdrawals at the same moment. After one earlier withdrawal, one of the two must be paid and the
 * other must block the card, because it would be the third within the time window.
 */
@SpringBootTest(properties = TestDatabase.URL)
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentWithdrawalTest {

    private static final int ROUNDS = 20;
    private static final BigDecimal AMOUNT = new BigDecimal("100");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AtmService atmService;

    @Test
    @DisplayName("After one withdrawal, two more at the same moment: one is paid and the other blocks the card")
    void theThirdWithdrawalBlocksTheCard() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            TestCard card = TestCard.create(jdbc, new BigDecimal("1000"));
            assertEquals("OK", withdraw(card.ref), "round " + round);

            List<String> results = Race.of(() -> withdraw(card.ref), () -> withdraw(card.ref));

            Collections.sort(results);
            assertEquals(List.of("BLOCKED", "OK"), results, "round " + round);
            assertEquals("BLOCKED_FRAUD", card.status(jdbc), "round " + round);
            assertEquals(0, new BigDecimal("800").compareTo(card.balance(jdbc)), "round " + round);
        }
    }

    @Test
    @DisplayName("Control: with no earlier withdrawal, both are paid and the card stays active")
    void twoWithdrawalsAreAllowed() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            TestCard card = TestCard.create(jdbc, new BigDecimal("1000"));

            List<String> results = Race.of(() -> withdraw(card.ref), () -> withdraw(card.ref));

            assertEquals(List.of("OK", "OK"), results, "round " + round);
            assertEquals("ACTIVE", card.status(jdbc), "round " + round);
        }
    }

    private String withdraw(String cardRef) {
        var result = atmService.withdraw(cardRef, AMOUNT);
        return result.approved() ? "OK" : card(cardRef);
    }

    private String card(String cardRef) {
        String status = jdbc.queryForObject("select status from card where card_ref = ?", String.class, cardRef);
        return "BLOCKED_FRAUD".equals(status) ? "BLOCKED" : "DECLINED";
    }
}
