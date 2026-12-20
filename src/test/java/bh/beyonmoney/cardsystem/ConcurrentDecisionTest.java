package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.service.RequestService;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The same decision sent twice at the same moment (a double click or a second tab). An unblock and a replacement
 * must each happen once: one call succeeds, the other is refused, and a replacement takes the fee once.
 * Runs in the separate test schema and is skipped when the database settings are not set.
 */
@SpringBootTest(properties = TestDatabase.URL)
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentDecisionTest {

    private static final int ROUNDS = 20;
    private static final BigDecimal START_BALANCE = new BigDecimal("100.000");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private RequestService requestService;

    @Test
    @DisplayName("The same unblock is executed twice together: the card is unblocked once, in every round")
    void unblockHappensOnce() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            Setup s = setup("UNBLOCK", "BLOCKED_PIN", null);

            List<String> results = race(s);

            assertEquals(List.of("OK", "REFUSED"), results, "round " + round);
            assertEquals("ACTIVE", s.card.status(jdbc), "round " + round);
            assertEquals(1, executedEntries(s), "round " + round + ": one history line");
        }
    }

    @Test
    @DisplayName("The same replacement is executed twice together: one new card and one fee, in every round")
    void replacementHappensOnce() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            Setup s = setup("CLOSE_REPLACE", "FROZEN", "LOST");

            List<String> results = race(s);

            assertEquals(List.of("OK", "REFUSED"), results, "round " + round);
            assertEquals("REPLACED", s.card.status(jdbc), "round " + round);
            assertEquals(2, cardsOfWallet(s), "round " + round + ": the old card and one new card");
            assertEquals(1, fees(s), "round " + round + ": one fee");
            assertEquals(1, executedEntries(s), "round " + round + ": one history line");
        }
    }

    private List<String> race(Setup s) throws Exception {
        List<String> results = Race.of(() -> execute(s), () -> execute(s));
        Collections.sort(results);
        return results;
    }

    /** A refused second click is the expected loser of the race. */
    private String execute(Setup s) {
        try {
            requestService.execute(s.requestNo, RequestTeam.CARDS_TEAM, s.staffEmail, null, null, null);
            return "OK";
        } catch (IllegalArgumentException refused) {
            return "REFUSED";
        } catch (RuntimeException other) {
            return "OTHER: " + other;
        }
    }

    private record Setup(TestCard card, byte[] requestId, String requestNo, String staffEmail) { }

    /** A new card and an opened request of the Cards team for it, with their own two employees and chat. */
    private Setup setup(String type, String cardStatus, String category) {
        TestCard card = TestCard.create(jdbc, START_BALANCE);
        jdbc.update("update card set status = ? where id = ?", cardStatus, card.id);
        byte[] customer = jdbc.queryForObject("select customer_id from card where id = ?", byte[].class, (Object) card.id);

        String tag = UUID.randomUUID().toString().substring(0, 8);
        byte[] agent = staff("agent-" + tag + "@example.com", "SUPPORT_AGENT");
        String email = "cards-" + tag + "@example.com";
        byte[] cards = staff(email, "CARDS_TEAM");

        byte[] chat = bytes(UUID.randomUUID());
        jdbc.update("insert into chat_session (id, chat_number, customer_id, typed_name, typed_cpr, typed_phone, "
                        + "record_found, status, agent_id) values (?, ?, ?, 'Concurrency Test', '000000000', '00000000', "
                        + "true, 'ACTIVE', ?)",
                chat, "CHT-" + tag, customer, agent);

        byte[] request = bytes(UUID.randomUUID());
        String requestNo = "REQ-" + tag.toUpperCase();
        jdbc.update("insert into request (id, request_no, request_type, card_id, customer_id, chat_id, owner_team, "
                        + "status, reason, reason_category, created_by, decided_by) "
                        + "values (?, ?, ?, ?, ?, ?, 'CARDS_TEAM', 'IN_REVIEW', 'concurrency test', ?, ?, ?)",
                request, requestNo, type, card.id, customer, chat, category, agent, cards);
        return new Setup(card, request, requestNo, email);
    }

    private byte[] staff(String email, String role) {
        byte[] id = bytes(UUID.randomUUID());
        jdbc.update("insert into staff_account (id, full_name, email, password_hash, role) "
                + "values (?, 'Concurrency Test', ?, 'no-login', ?)", id, email, role);
        return id;
    }

    private int executedEntries(Setup s) {
        return jdbc.queryForObject("select count(*) from request_status_history where request_id = ? "
                + "and new_status = 'EXECUTED'", Integer.class, (Object) s.requestId);
    }

    private int cardsOfWallet(Setup s) {
        return jdbc.queryForObject("select count(*) from card where wallet_id = ?", Integer.class,
                (Object) s.card.walletId);
    }

    private int fees(Setup s) {
        return jdbc.queryForObject("select count(*) from card_transaction t join card c on c.id = t.card_id "
                + "where c.wallet_id = ? and t.tx_type = 'FEE'", Integer.class, (Object) s.card.walletId);
    }

    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
