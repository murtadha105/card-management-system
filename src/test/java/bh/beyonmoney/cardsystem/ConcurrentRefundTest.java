package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.service.HeldPaymentService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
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
 * Two employees refund the same held payment at the same moment. The money must go back once: one call returns
 * the amount, the other is refused, the wallet receives the amount once and one REFUND transaction exists.
 *
 * The test runs on the development database. It creates its own customer, wallet, card, payment and held payment
 * (all with random values), touches no other row and deletes everything it created at the end. It is skipped when
 * the database settings are not set.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentRefundTest {

    private static final int ROUNDS = 20;
    private static final BigDecimal START_BALANCE = new BigDecimal("100.000");
    private static final BigDecimal AMOUNT = new BigDecimal("10.000");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private HeldPaymentService heldPaymentService;

    private UUID customer;
    private UUID wallet;
    private UUID card;
    private UUID payment;
    private UUID held;

    @BeforeEach
    void createOwnPayment() {
        customer = UUID.randomUUID();
        wallet = UUID.randomUUID();
        card = UUID.randomUUID();
        payment = UUID.randomUUID();
        held = UUID.randomUUID();
        String digits = String.valueOf(10_000_000 + (int) (Math.random() * 89_999_999));

        jdbc.update("insert into customer (id, cpr, full_name, date_of_birth, address, email, mobile) "
                        + "values (?, ?, 'Concurrency Test A2', '1990-01-01', 'test address', ?, ?)",
                bytes(customer), "8" + digits, "a2-" + digits + "@example.com", "9" + digits.substring(1));
        jdbc.update("insert into wallet (id, customer_id, balance) values (?, ?, ?)",
                bytes(wallet), bytes(customer), START_BALANCE);
        jdbc.update("insert into card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date) "
                        + "values (?, ?, ?, '999999', '0000', 'VIRTUAL', '2030-01-01')",
                bytes(card), bytes(customer), bytes(wallet));
        jdbc.update("insert into card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at) "
                        + "values (?, ?, 'PURCHASE', ?, 'NEEDS_REVIEW', 'Concurrency Test A2', now(3))",
                bytes(payment), bytes(card), AMOUNT);
        jdbc.update("insert into held_payment (id, transaction_id, status, release_due_at) "
                        + "values (?, ?, 'NEEDS_REVIEW', now())",
                bytes(held), bytes(payment));
    }

    @AfterEach
    void deleteEverythingItCreated() {
        removeRefundTransactions();
        jdbc.update("delete from held_payment where id = ?", bytes(held));
        jdbc.update("delete from card_transaction where id = ?", bytes(payment));
        jdbc.update("delete from card where id = ?", bytes(card));
        jdbc.update("delete from wallet where id = ?", bytes(wallet));
        jdbc.update("delete from customer where id = ?", bytes(customer));
    }

    @Test
    @DisplayName("Two employees refund the same held payment together: the money goes back once, in every round")
    void theMoneyGoesBackOnce() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            backToNeedsReview();

            List<String> results = race(this::realRefund, this::realRefund);

            Collections.sort(results);
            assertEquals(List.of("OK", "REFUSED"), results, "round " + round + ": one refund must work and one must be refused");
            assertEquals(0, START_BALANCE.add(AMOUNT).compareTo(walletBalance()),
                    "round " + round + ": the wallet must receive the amount once");
            assertEquals(1, refundTransactions(), "round " + round + ": one REFUND transaction");
            assertEquals("REFUNDED", heldStatus(), "round " + round);
        }
    }

    @Test
    @DisplayName("Control: reading the status first and paying later credits the wallet twice (the race the real refund avoids)")
    void controlReadThenPayCreditsTwice() throws Exception {
        int roundsWithDoubleCredit = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            backToNeedsReview();

            race(this::readThenPay, this::readThenPay);

            if (walletBalance().compareTo(START_BALANCE.add(AMOUNT)) > 0) {
                roundsWithDoubleCredit++;
            }
        }
        assertTrue(roundsWithDoubleCredit > 0, "the control must show the double credit, otherwise the test proves nothing");
    }

    /** The real code. A refused refund is the expected loser of the race. */
    private String realRefund() {
        try {
            heldPaymentService.refund(held);
            return "OK";
        } catch (IllegalArgumentException refused) {
            return "REFUSED";
        } catch (RuntimeException other) {
            return "OTHER: " + other;
        }
    }

    /** The unsafe way, only for the control: check first, then pay without checking again. */
    private String readThenPay() {
        if (!"NEEDS_REVIEW".equals(heldStatus())) {
            return "REFUSED";
        }
        pause(30);
        jdbc.update("update wallet set balance = balance + ? where id = ?", AMOUNT, bytes(wallet));
        jdbc.update("update held_payment set status = 'REFUNDED' where id = ?", bytes(held));
        return "OK";
    }

    private List<String> race(Callable<String> a, Callable<String> b) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        try {
            Future<String> fa = pool.submit(() -> { ready.countDown(); go.await(); return a.call(); });
            Future<String> fb = pool.submit(() -> { ready.countDown(); go.await(); return b.call(); });
            ready.await();
            go.countDown();
            List<String> results = new ArrayList<>();
            results.add(fa.get(20, TimeUnit.SECONDS));
            results.add(fb.get(20, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void backToNeedsReview() {
        removeRefundTransactions();
        jdbc.update("update held_payment set status = 'NEEDS_REVIEW' where id = ?", bytes(held));
        jdbc.update("update card_transaction set status = 'NEEDS_REVIEW' where id = ?", bytes(payment));
        jdbc.update("update wallet set balance = ? where id = ?", START_BALANCE, bytes(wallet));
    }

    /** The held payment points at its refund transaction, so the link is cut before the transaction is deleted. */
    private void removeRefundTransactions() {
        jdbc.update("update held_payment set refund_tx_id = null where id = ?", bytes(held));
        jdbc.update("delete from card_transaction where related_tx_id = ?", bytes(payment));
    }

    private BigDecimal walletBalance() {
        return jdbc.queryForObject("select balance from wallet where id = ?", BigDecimal.class, bytes(wallet));
    }

    private String heldStatus() {
        return jdbc.queryForObject("select status from held_payment where id = ?", String.class, bytes(held));
    }

    private int refundTransactions() {
        return jdbc.queryForObject("select count(*) from card_transaction where related_tx_id = ? and tx_type = 'REFUND'",
                Integer.class, bytes(payment));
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
}
