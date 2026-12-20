package bh.beyonmoney.cardsystem;

/**
 * The newer concurrency tests run in their own schema. A block or a released payment writes to the audit log, which
 * cannot be deleted, so their rows would stay in the development database for good.
 */
final class TestDatabase {

    static final String URL = "spring.datasource.url=jdbc:mysql://localhost:3306/card_mgmt_test"
            + "?createDatabaseIfNotExist=true&connectionTimeZone=%2B03:00&forceConnectionTimeZoneToSession=true";

    private TestDatabase() {
    }
}
