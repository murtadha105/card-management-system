package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Two employees of the Cards team open the same pending request at the same moment. The request must be
 * opened once: one of them gets 1 updated row, the other gets 0.
 *
 * The test runs on the development database, so it creates one request of its own (a reason that says so),
 * touches no other row and deletes that request at the end. It is skipped when the database settings are not set.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentClaimTest {

    private static final int ROUNDS = 20;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private CardRequestRepository requests;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID requestId;
    private UUID first;
    private UUID second;

    @BeforeEach
    void createOwnRequest() {
        UUID creator = staffId("ahmed.agent@example.com");
        first = staffId("khalid.cards@example.com");
        second = staffId("cards.agent@example.com");

        // Any card without an open request, and any chat: they only serve as parents of the test request.
        var card = jdbc.queryForMap("select c.id, c.customer_id from card c "
                + "where not exists (select 1 from request r where r.open_target = c.id and r.open_flag = 1) limit 1");
        byte[] chat = jdbc.queryForObject("select id from chat_session limit 1", byte[].class);

        requestId = UUID.randomUUID();
        jdbc.update("insert into request (id, request_no, request_type, card_id, customer_id, chat_id, owner_team, "
                        + "status, reason, created_by) values (?, ?, 'UNBLOCK', ?, ?, ?, 'CARDS_TEAM', 'PENDING', ?, ?)",
                bytes(requestId), "REQ-A2" + requestId.toString().substring(0, 8).toUpperCase(),
                card.get("id"), card.get("customer_id"), chat,
                "concurrency test A2, deleted at the end of the test", bytes(creator));
    }

    @AfterEach
    void deleteOwnRequest() {
        // The bell writes notifications that point to the request, so they go first.
        jdbc.update("delete from notification where request_id = ?", bytes(requestId));
        jdbc.update("delete from request where id = ?", bytes(requestId));
    }

    @Test
    @DisplayName("Two employees open the same request together: exactly one wins, in every round")
    void exactlyOneEmployeeOpensTheRequest() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            backToPending();

            List<Integer> results = race(() -> realClaim(first), () -> realClaim(second));

            Collections.sort(results);
            assertEquals(List.of(0, 1), results, "round " + round + ": one claim must win and one must lose");
            assertEquals("IN_REVIEW", statusInDatabase(), "round " + round);
        }
    }

    @Test
    @DisplayName("Control: reading the status first and writing later lets both win (this is the race the real claim avoids)")
    void controlReadThenWriteLetsBothWin() throws Exception {
        int roundsWithTwoWinners = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            backToPending();

            List<Integer> results = race(() -> readThenWrite(first), () -> readThenWrite(second));

            if (results.stream().mapToInt(Integer::intValue).sum() == 2) {
                roundsWithTwoWinners++;
            }
        }
        assertTrue(roundsWithTwoWinners > 0, "the control must show the double claim, otherwise the test proves nothing");
    }

    /** The real code: one conditional UPDATE (where status = PENDING) in its own transaction. */
    private int realClaim(UUID staff) {
        Integer updated = new TransactionTemplate(transactionManager).execute(status ->
                requests.claim(requestId, staff, RequestTeam.CARDS_TEAM, RequestStatus.PENDING, RequestStatus.IN_REVIEW));
        return updated == null ? 0 : updated;
    }

    /** The unsafe way, only for the control: check first, then write without checking again. */
    private int readThenWrite(UUID staff) {
        String status = statusInDatabase();
        if (!"PENDING".equals(status)) {
            return 0;
        }
        pause(30);
        return jdbc.update("update request set status = 'IN_REVIEW', decided_by = ? where id = ?",
                bytes(staff), bytes(requestId));
    }

    private List<Integer> race(Callable<Integer> a, Callable<Integer> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<Integer> fa = pool.submit(() -> { ready.countDown(); go.await(); return a.call(); });
            Future<Integer> fb = pool.submit(() -> { ready.countDown(); go.await(); return b.call(); });
            ready.await();
            go.countDown();
            List<Integer> results = new ArrayList<>();
            results.add(fa.get(15, TimeUnit.SECONDS));
            results.add(fb.get(15, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void backToPending() {
        jdbc.update("update request set status = 'PENDING', decided_by = null where id = ?", bytes(requestId));
    }

    private String statusInDatabase() {
        return jdbc.queryForObject("select status from request where id = ?", String.class, bytes(requestId));
    }

    private UUID staffId(String email) {
        return uuid(jdbc.queryForObject("select id from staff_account where email = ?", byte[].class, email));
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }

    private static UUID uuid(byte[] value) {
        ByteBuffer buffer = ByteBuffer.wrap(value);
        return new UUID(buffer.getLong(), buffer.getLong());
    }
}
