package bh.beyonmoney.cardsystem.config;

import jakarta.persistence.Table;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.EventTypeSets;

import java.security.SecureRandom;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.EnumSet;

public class RandomIdGenerator implements BeforeExecutionGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long MIN = 1_000_000_000L;      
    private static final long RANGE = 9_000_000_000L;
    private static final int MAX_ATTEMPTS = 20;
    private static final java.util.List<String> TABLES = java.util.List.of(
            "staff_account", "customer", "wallet", "card", "card_transaction", "held_payment",
            "chat_session", "request", "access_request", "chat_document", "notification");
    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner,

                           Object currentValue, EventType eventType) {
        String table = owner.getClass().getAnnotation(Table.class).name();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long candidate = MIN + RANDOM.nextLong(RANGE);
//            boolean taken = session.doReturningWork(connection -> {
//                try (PreparedStatement statement =
//                             connection.prepareStatement("SELECT 1 FROM " + table + " WHERE id = ?")) {
//                    statement.setLong(1, candidate);
//                    try (ResultSet rows = statement.executeQuery()) {
//                        return rows.next();
//                    }
//                }
//            });

            boolean taken = session.doReturningWork(connection -> {
                for (String t : TABLES) {
                    if (existsIn(connection, t, candidate)) {
                        return true;
                    }
                }
                return false;
            });

            if (!taken) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique id for table " + table);
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EventTypeSets.INSERT_ONLY;
    }

    private boolean existsIn(java.sql.Connection connection, String table, long id) throws java.sql.SQLException {
        try (PreparedStatement statement =
                     connection.prepareStatement("SELECT 1 FROM " + table + " WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

}