package bh.beyonmoney.cardsystem.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ReferenceGeneratorTest {

    @Test
    @DisplayName("100,000 references have the right form and never repeat")
    void formAndUniqueness() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            String reference = ReferenceGenerator.next("CRD-");
            assertTrue(reference.matches("CRD-[0-9A-HJKMNP-TV-Z]{16}"), reference);
            assertTrue(reference.length() <= 20);
            assertTrue(seen.add(reference));
        }
    }

    @Test
    @DisplayName("A customer reference is always 12 digits")
    void customerReference() {
        for (int i = 0; i < 10_000; i++) {
            assertTrue(ReferenceGenerator.nextCustomerRef().matches("[1-9]\\d{11}"));
        }
    }
}
