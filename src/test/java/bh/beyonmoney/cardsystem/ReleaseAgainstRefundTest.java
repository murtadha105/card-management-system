package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.service.HeldPaymentService;
import bh.beyonmoney.cardsystem.staff.ProcessorOutcome;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The scheduled return of a held payment and a manual refund run at the same moment. The money must go back once.
 */
@SpringBootTest(properties = TestDatabase.URL)
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ReleaseAgainstRefundTest {

    private static final int ROUNDS = 20;
    private static final BigDecimal START = new BigDecimal("100");
    private static final BigDecimal AMOUNT = new BigDecimal("10");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private HeldPaymentService heldPaymentService;

    @Test
    @DisplayName("Automatic return and manual refund together: the wallet receives the money once, in every round")
    void theMoneyGoesBackOnce() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            TestCard card = TestCard.create(jdbc, START);
            heldPaymentService.create(card.ref, "Release test", AMOUNT, ProcessorOutcome.RETURNS);
            byte[] held = jdbc.queryForObject("select h.id from held_payment h join card_transaction t "
                    + "on t.id = h.transaction_id where t.card_id = ?", byte[].class, (Object) card.id);
            jdbc.update("update held_payment set release_due_at = ? where id = ?",
                    LocalDateTime.now().minusMinutes(1), held);
            UUID heldId = TestCard.uuid(held);

            List<String> results = Race.of(
                    () -> {
                        heldPaymentService.processDue();
                        return "RETURNED";
                    },
                    () -> {
                        try {
                            heldPaymentService.refund(heldId);
                            return "REFUNDED";
                        } catch (IllegalArgumentException refused) {
                            return "REFUSED";
                        }
                    });

            assertEquals(List.of("RETURNED", "REFUSED"), results, "round " + round);
            assertEquals(0, START.compareTo(card.balance(jdbc)), "round " + round + ": paid back once");
            assertEquals(1, jdbc.queryForObject("select count(*) from card_transaction where card_id = ? "
                    + "and tx_type = 'REFUND'", Integer.class, (Object) card.id), "round " + round);
        }
    }
}
