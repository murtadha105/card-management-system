package bh.beyonmoney.cardsystem.staff;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fee rule of a replacement card: lost, stolen and damaged pay; only fraud is free. */
class ReplaceReasonTest {

    @Test
    @DisplayName("Lost, stolen and damaged cards pay the fee; a fraud case is free")
    void onlyFraudIsFree() {
        assertFalse(ReplaceReason.LOST.isFeeFree());
        assertFalse(ReplaceReason.STOLEN.isFeeFree());
        assertFalse(ReplaceReason.DAMAGED.isFeeFree());
        assertTrue(ReplaceReason.FRAUD.isFeeFree());
    }
}
