package bh.beyonmoney.cardsystem.service;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Makes the number of a replacement card: the same first 6 digits as the old card (same product),
 * 9 random digits, and a Luhn check digit so the number is valid. Only the last 4 digits are kept.
 */
@Component
public class CardNumberGenerator {

    private final SecureRandom random = new SecureRandom();

    /** Returns the last 4 digits of a new valid 16-digit number that starts with first6. */
    public String nextLast4(String first6) {
        StringBuilder digits = new StringBuilder(first6);
        for (int i = 0; i < 9; i++) {
            digits.append(random.nextInt(10));
        }
        digits.append(luhnCheckDigit(digits.toString()));
        return digits.substring(12);
    }

    static int luhnCheckDigit(String partial) {
        int sum = 0;
        boolean doubleIt = true;
        for (int i = partial.length() - 1; i >= 0; i--) {
            int digit = partial.charAt(i) - '0';
            if (doubleIt) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            doubleIt = !doubleIt;
        }
        return (10 - sum % 10) % 10;
    }
}
