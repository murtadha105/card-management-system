package bh.beyonmoney.cardsystem.service;

import org.springframework.stereotype.Service;

@Service
public class VerificationService {

    private static final int NEEDED_CORRECT = 2;
    private static final int MAX_WRONG = 2;
    private static final int MAX_SKIPPED = 1;
    private static final int OTHER_QUESTIONS = 4;

    /**
     * The date of birth must be right and at least two of the other four answers must be right. The registered
     * mobile number is one of those four but it is required: a chat is linked by the CPR alone, so the number
     * is what tells the customer from someone who only knows the CPR. It cannot be skipped or wrong.
     * mobileAnswer is MATCH, NO_MATCH, SKIP or NONE (not asked yet).
     */
    public VerificationOutcome decide(boolean dateOfBirthChecked, boolean dateOfBirthCorrect, String mobileAnswer,
                                      int correctOthers, int wrongOthers, int skippedOthers) {
        if (dateOfBirthChecked && !dateOfBirthCorrect) {
            return VerificationOutcome.FAILED;
        }
        if ("NO_MATCH".equals(mobileAnswer) || "SKIP".equals(mobileAnswer)) {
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
        if (dateOfBirthChecked && correctOthers >= NEEDED_CORRECT && "MATCH".equals(mobileAnswer)) {
            return VerificationOutcome.VERIFIED;
        }
        return VerificationOutcome.IN_PROGRESS;
    }
}