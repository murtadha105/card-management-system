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

    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner,
                           Object currentValue, EventType eventType) {
        String table = owner.getClass().getAnnotation(Table.class).name();
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            long candidate = MIN + RANDOM.nextLong(RANGE);
            boolean taken = session.doReturningWork(connection -> {
                try (PreparedStatement statement =
                             connection.prepareStatement("SELECT 1 FROM " + table + " WHERE id = ?")) {
                    statement.setLong(1, candidate);
                    try (ResultSet rows = statement.executeQuery()) {
                        return rows.next();
                    }
                }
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
}