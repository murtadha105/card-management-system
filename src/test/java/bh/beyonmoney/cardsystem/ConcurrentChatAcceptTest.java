package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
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
import java.time.LocalDateTime;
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
 * Three agents press Accept on the same waiting chat at the same moment. The chat must be taken once:
 * one agent gets 1 updated row and the other two get 0.
 *
 * The test runs on the development database, so it creates one chat of its own (the name says so),
 * touches no other row and deletes that chat at the end. It is skipped when the database settings are not set.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentChatAcceptTest {

    private static final int ROUNDS = 20;

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ChatSessionRepository chats;
    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID chatId;
    private List<UUID> agents;

    @BeforeEach
    void createOwnChat() {
        agents = List.of(staffId("ahmed.agent@example.com"),
                staffId("khalid.cards@example.com"),
                staffId("cards.agent@example.com"));

        chatId = UUID.randomUUID();
        jdbc.update("insert into chat_session (id, chat_number, typed_name, typed_cpr, typed_phone, record_found, status) "
                        + "values (?, ?, 'Concurrency test A3', '000000000', '00000000', false, 'WAITING')",
                bytes(chatId), "CHAT-A3" + chatId.toString().substring(0, 8).toUpperCase());
    }

    @AfterEach
    void deleteOwnChat() {
        jdbc.update("delete from chat_session where id = ?", bytes(chatId));
    }

    @Test
    @DisplayName("Three agents accept the same waiting chat together: exactly one wins, in every round")
    void exactlyOneAgentAcceptsTheChat() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            backToWaiting();

            List<Integer> results = race(agents.stream().<Callable<Integer>>map(a -> () -> realAccept(a)).toList());

            Collections.sort(results);
            assertEquals(List.of(0, 0, 1), results, "round " + round + ": one accept must win and two must lose");
            assertEquals("ACTIVE", statusInDatabase(), "round " + round);
            assertTrue(agents.contains(agentInDatabase()), "round " + round + ": the chat belongs to one of the three agents");
        }
    }

    @Test
    @DisplayName("Control: reading the status first and writing later lets several agents win (the race the real accept avoids)")
    void controlReadThenWriteLetsSeveralWin() throws Exception {
        int roundsWithSeveralWinners = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            backToWaiting();

            List<Integer> results = race(agents.stream().<Callable<Integer>>map(a -> () -> readThenWrite(a)).toList());

            if (results.stream().mapToInt(Integer::intValue).sum() > 1) {
                roundsWithSeveralWinners++;
            }
        }
        assertTrue(roundsWithSeveralWinners > 0, "the control must show the double accept, otherwise the test proves nothing");
    }

    /** The real code: one conditional UPDATE (where status = WAITING) in its own transaction. */
    private int realAccept(UUID agent) {
        Integer updated = new TransactionTemplate(transactionManager).execute(status ->
                chats.accept(chatId, agent, ChatStatus.WAITING, ChatStatus.ACTIVE, LocalDateTime.now()));
        return updated == null ? 0 : updated;
    }

    /** The unsafe way, only for the control: check first, then write without checking again. */
    private int readThenWrite(UUID agent) {
        if (!"WAITING".equals(statusInDatabase())) {
            return 0;
        }
        pause(30);
        return jdbc.update("update chat_session set status = 'ACTIVE', agent_id = ? where id = ?",
                bytes(agent), bytes(chatId));
    }

    private List<Integer> race(List<Callable<Integer>> actions) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        CountDownLatch ready = new CountDownLatch(actions.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> action : actions) {
                futures.add(pool.submit(() -> { ready.countDown(); go.await(); return action.call(); }));
            }
            ready.await();
            go.countDown();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> f : futures) {
                results.add(f.get(15, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void backToWaiting() {
        jdbc.update("update chat_session set status = 'WAITING', agent_id = null, accepted_at = null where id = ?", bytes(chatId));
    }

    private String statusInDatabase() {
        return jdbc.queryForObject("select status from chat_session where id = ?", String.class, bytes(chatId));
    }

    private UUID agentInDatabase() {
        return uuid(jdbc.queryForObject("select agent_id from chat_session where id = ?", byte[].class, bytes(chatId)));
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
