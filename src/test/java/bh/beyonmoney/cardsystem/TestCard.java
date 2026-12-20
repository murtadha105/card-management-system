package bh.beyonmoney.cardsystem;

import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** A new customer, wallet and card for one round of a test in the separate test schema. */
final class TestCard {

    final byte[] id;
    final byte[] walletId;
    final String ref;

    private TestCard(byte[] id, byte[] walletId, String ref) {
        this.id = id;
        this.walletId = walletId;
        this.ref = ref;
    }

    static TestCard create(JdbcTemplate jdbc, BigDecimal balance) {
        byte[] customer = bytes(UUID.randomUUID());
        byte[] wallet = bytes(UUID.randomUUID());
        byte[] card = bytes(UUID.randomUUID());
        String digits = String.valueOf(ThreadLocalRandom.current().nextInt(10_000_000, 99_999_999));
        jdbc.update("insert into customer (id, cpr, full_name, date_of_birth, address, email, mobile) "
                        + "values (?, ?, 'Concurrency Test', '1990-01-01', 'test address', ?, ?)",
                customer, "8" + digits, "t-" + digits + "@example.com", "9" + digits.substring(1));
        jdbc.update("insert into wallet (id, customer_id, balance) values (?, ?, ?)", wallet, customer, balance);
        jdbc.update("insert into card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date) "
                + "values (?, ?, ?, '999999', '0002', 'VIRTUAL', '2030-01-01')", card, customer, wallet);
        String ref = jdbc.queryForObject("select card_ref from card where id = ?", String.class, (Object) card);
        return new TestCard(card, wallet, ref);
    }

    String status(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select status from card where id = ?", String.class, (Object) id);
    }

    BigDecimal balance(JdbcTemplate jdbc) {
        return jdbc.queryForObject("select balance from wallet where id = ?", BigDecimal.class, (Object) walletId);
    }

    static UUID uuid(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        return new UUID(buffer.getLong(), buffer.getLong());
    }

    private static byte[] bytes(UUID id) {
        return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
    }
}
