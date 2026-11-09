package bh.beyonmoney.cardsystem.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UuidV7GeneratorTest {

    @Test
    @DisplayName("Every id is a valid version 7 UUID, carries the current time, and 100,000 ids never repeat")
    void validTimedAndUnique() {
        long before = System.currentTimeMillis();
        Set<UUID> seen = new HashSet<>();

        for (int i = 0; i < 100_000; i++) {
            UUID id = UuidV7Generator.next();
            assertEquals(7, id.version());
            assertEquals(2, id.variant());
            long millis = id.getMostSignificantBits() >>> 16;
            assertTrue(millis >= before && millis <= System.currentTimeMillis());
            assertTrue(seen.add(id));
        }
    }
}
