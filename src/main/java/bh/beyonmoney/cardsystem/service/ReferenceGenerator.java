package bh.beyonmoney.cardsystem.service;

import java.security.SecureRandom;

/**
 * The public references of cards, requests, transactions, chats, wallets and customers. They come from
 * SecureRandom and the database is never read: the size makes a repeat practically impossible,
 * and the UNIQUE constraint of each column would refuse one anyway.
 */
public final class ReferenceGenerator {

    // Crockford Base32: no I, L, O or U, so a reference is hard to misread.
    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final int RANDOM_CHARACTERS = 16;
    private static final long CUSTOMER_MIN = 100_000_000_000L;
    private static final long CUSTOMER_RANGE = 900_000_000_000L;
    private static final SecureRandom RANDOM = new SecureRandom();

    private ReferenceGenerator() { }

    /** The prefix, then 16 random characters (80 bits). */
    public static String next(String prefix) {
        StringBuilder reference = new StringBuilder(prefix);
        for (int i = 0; i < RANDOM_CHARACTERS; i++) {
            reference.append(ALPHABET[RANDOM.nextInt(ALPHABET.length)]);
        }
        return reference.toString();
    }

    /** A customer reference: 12 digits, the first one never zero. */
    public static String nextCustomerRef() {
        return String.valueOf(CUSTOMER_MIN + RANDOM.nextLong(CUSTOMER_RANGE));
    }
}
