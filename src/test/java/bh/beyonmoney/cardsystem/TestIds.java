package bh.beyonmoney.cardsystem;

import java.util.UUID;

/** Short, readable ids for the tests. */
public final class TestIds {

    private TestIds() { }

    public static UUID uid(long n) {
        return new UUID(0L, n);
    }
}
