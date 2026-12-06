package bh.beyonmoney.cardsystem;

import bh.beyonmoney.cardsystem.service.AtmService;
import bh.beyonmoney.cardsystem.service.ShopService;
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
 * The same card is used at the ATM and in the virtual shop at the same moment. The wallet holds 400 BHD, the ATM
 * withdraws 200 and the shop takes 300. Both cannot be paid (500 is more than 400), so exactly one must work, the
 * other must be declined and the wallet must never go below zero.
 *
 * The test runs on the development database. It creates its own customer, wallet and card (random values), touches
 * no other row and deletes everything it created at the end. It is skipped when the database settings are not set.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DB_USER", matches = ".+")
class ConcurrentAtmAndShopTest {

    private static final int ROUNDS = 20;
    private static final BigDecimal ATM_AMOUNT = new BigDecimal("200");
    private static final BigDecimal SHOP_AMOUNT = new BigDecimal("300");

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AtmService atmService;
    @Autowired
    private ShopService shopService;

    private UUID customer;
    private UUID wallet;
    private UUID card;
    private String cardRef;

    @BeforeEach
    void createOwnCard() {
        customer = UUID.randomUUID();
        wallet = UUID.randomUUID();
        card = UUID.randomUUID();
        String digits = String.valueOf(10_000_000 + (int) (Math.random() * 89_999_999));

        jdbc.update("insert into customer (id, cpr, full_name, date_of_birth, address, email, mobile) "
                        + "values (?, ?, 'Concurrency Test ATM+Shop', '1990-01-01', 'test address', ?, ?)",
                bytes(customer), "8" + digits, "a3-" + digits + "@example.com", "9" + digits.substring(1));
        jdbc.update("insert into wallet (id, customer_id, balance) values (?, ?, 400)", bytes(wallet), bytes(customer));
        jdbc.update("insert into card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date) "
                        + "values (?, ?, ?, '999999', '0001', 'VIRTUAL', '2030-01-01')",
                bytes(card), bytes(customer), bytes(wallet));
        cardRef = jdbc.queryForObject("select card_ref from card where id = ?", String.class, bytes(card));
    }

    @AfterEach
    void deleteEverythingItCreated() {
        clearHistory();
        jdbc.update("delete from card where id = ?", bytes(card));
        jdbc.update("delete from wallet where id = ?", bytes(wallet));
        jdbc.update("delete from customer where id = ?", bytes(customer));
    }

    @Test
    @DisplayName("400 in the wallet, ATM 200 and shop 300 at the same moment: only one works, the balance never goes below zero")
    void onlyOneOfTheTwoWorks() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            resetRound(new BigDecimal("400"));

            List<String> results = race(this::atm, this::shop);

            assertEquals(1, results.stream().filter(r -> r.startsWith("OK")).count(),
                    "round " + round + ": exactly one must be paid, got " + results);
            BigDecimal balance = walletBalance();
            assertTrue(balance.signum() >= 0, "round " + round + ": the wallet went below zero: " + balance);
            boolean atmWon = results.contains("OK-ATM");
            assertEquals(0, new BigDecimal(atmWon ? "200" : "100").compareTo(balance),
                    "round " + round + ": the balance must match the one payment that worked, got " + balance);
            assertEquals(1, successfulTransactions(), "round " + round + ": one transaction only");
        }
    }

    @Test
    @DisplayName("Control: 600 in the wallet covers both, so both work and 100 is left")
    void bothWorkWhenTheBalanceCoversBoth() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            resetRound(new BigDecimal("600"));

            List<String> results = race(this::atm, this::shop);

            Collections.sort(results);
            assertEquals(List.of("OK-ATM", "OK-SHOP"), results, "round " + round);
            assertEquals(0, new BigDecimal("100").compareTo(walletBalance()), "round " + round);
        }
    }

    private String atm() {
        return atmService.withdraw(cardRef, ATM_AMOUNT).approved() ? "OK-ATM" : "DECLINED-ATM";
    }

    private String shop() {
        return shopService.pay(cardRef, SHOP_AMOUNT, ShopService.Mode.SUCCESS).approved() ? "OK-SHOP" : "DECLINED-SHOP";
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
            results.add(fa.get(30, TimeUnit.SECONDS));
            results.add(fb.get(30, TimeUnit.SECONDS));
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void resetRound(BigDecimal balance) {
        clearHistory();
        jdbc.update("update wallet set balance = ? where id = ?", balance, bytes(wallet));
    }

    private void clearHistory() {
        jdbc.update("delete from card_transaction where card_id = ?", bytes(card));
    }

    private BigDecimal walletBalance() {
        return jdbc.queryForObject("select balance from wallet where id = ?", BigDecimal.class, bytes(wallet));
    }

    private int successfulTransactions() {
        return jdbc.queryForObject("select count(*) from card_transaction where card_id = ? and status = 'SUCCESSFUL' "
                + "and tx_type in ('ATM_WITHDRAWAL','PURCHASE')", Integer.class, bytes(card));
    }

    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
