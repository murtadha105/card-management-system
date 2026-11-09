package bh.beyonmoney.cardsystem.config;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.EventTypeSets;

import java.security.SecureRandom;
import java.util.EnumSet;

/** A random 10-digit id, made without reading the database. The primary key refuses the rare repeat. */
public class RandomIdGenerator implements BeforeExecutionGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final long MIN = 1_000_000_000L;
    private static final long RANGE = 9_000_000_000L;

    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner,
                           Object currentValue, EventType eventType) {
        return MIN + RANDOM.nextLong(RANGE);
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EventTypeSets.INSERT_ONLY;
    }
}
