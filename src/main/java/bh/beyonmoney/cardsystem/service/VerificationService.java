package bh.beyonmoney.cardsystem.service;

import org.springframework.stereotype.Service;

@Service
public class VerificationService {

    private static final int NEEDED_CORRECT = 2;
    private static final int MAX_WRONG = 2;
    private static final int MAX_SKIPPED = 1;
    private static final int OTHER_QUESTIONS = 4;

    public VerificationOutcome decide(boolean dateOfBirthChecked, boolean dateOfBirthCorrect,
                                      int correctOthers, int wrongOthers, int skippedOthers) {
        if (dateOfBirthChecked && !dateOfBirthCorrect) {
            return VerificationOutcome.FAILED;
        }
        if (wrongOthers >= MAX_WRONG) {
            return VerificationOutcome.FAILED;
        }
        if (skippedOthers > MAX_SKIPPED) {
            return VerificationOutcome.FAILED;
        }
        int notAskedYet = OTHER_QUESTIONS - correctOthers - wrongOthers - skippedOthers;
        if (correctOthers + notAskedYet < NEEDED_CORRECT) {
            return VerificationOutcome.FAILED;
        }
        if (dateOfBirthChecked && correctOthers >= NEEDED_CORRECT) {
            return VerificationOutcome.VERIFIED;
        }
        return VerificationOutcome.IN_PROGRESS;
    }
}