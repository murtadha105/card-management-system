package bh.beyonmoney.cardsystem.config;

import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.EventTypeSets;

import java.security.SecureRandom;
import java.util.EnumSet;
import java.util.UUID;

/**
 * UUID version 7 (RFC 9562): 48 bits of time in milliseconds, then 74 bits from SecureRandom.
 * The database is never read: the random part makes a repeat practically impossible,
 * and the primary key would refuse one anyway.
 */
public class UuidV7Generator implements BeforeExecutionGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    static UUID next() {
        long high = (System.currentTimeMillis() << 16) | 0x7000L | (RANDOM.nextLong() & 0x0FFFL);
        long low = 0x8000000000000000L | (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL);
        return new UUID(high, low);
    }

    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner,
                           Object currentValue, EventType eventType) {
        return next();
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EventTypeSets.INSERT_ONLY;
    }
}
