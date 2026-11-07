package bh.beyonmoney.cardsystem.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The verification rule of the agent: the date of birth must be right, at least two of the other four answers must
 * be right, and the registered mobile number is required because a chat is linked by the CPR alone.
 * The counts include the mobile answer, like the controller sends them.
 */
class VerificationServiceTest {

    private final VerificationService service = new VerificationService();

    @Test
    @DisplayName("Date of birth right, mobile right and one more right: verified")
    void verifiedWithMobileAndOneMore() {
        assertEquals(VerificationOutcome.VERIFIED, service.decide(true, true, "MATCH", 2, 0, 0));
    }

    @Test
    @DisplayName("Two other answers right but the mobile number was not asked yet: still in progress, not verified")
    void notVerifiedUntilTheMobileIsAsked() {
        assertEquals(VerificationOutcome.IN_PROGRESS, service.decide(true, true, "NONE", 2, 0, 0));
    }

    @Test
    @DisplayName("A wrong mobile number fails the verification, even when other answers are right")
    void wrongMobileFails() {
        assertEquals(VerificationOutcome.FAILED, service.decide(true, true, "NO_MATCH", 2, 1, 0));
    }

    @Test
    @DisplayName("The mobile number cannot be skipped")
    void skippedMobileFails() {
        assertEquals(VerificationOutcome.FAILED, service.decide(true, true, "SKIP", 2, 0, 1));
    }

    @Test
    @DisplayName("A wrong date of birth fails the verification")
    void wrongDateOfBirthFails() {
        assertEquals(VerificationOutcome.FAILED, service.decide(true, false, "MATCH", 2, 0, 0));
    }

    @Test
    @DisplayName("Only one right answer so far: still in progress")
    void oneRightAnswerIsNotEnough() {
        assertEquals(VerificationOutcome.IN_PROGRESS, service.decide(true, true, "MATCH", 1, 0, 0));
    }

    @Test
    @DisplayName("Date of birth not asked yet: not verified")
    void dateOfBirthMustBeAsked() {
        assertEquals(VerificationOutcome.IN_PROGRESS, service.decide(false, false, "MATCH", 2, 0, 0));
    }
}
