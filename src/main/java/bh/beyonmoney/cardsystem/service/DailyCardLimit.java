package bh.beyonmoney.cardsystem.service;

import java.math.BigDecimal;

/** The message for the customer when ATM cash and purchases together would go over the card's daily limit. */
final class DailyCardLimit {

    private DailyCardLimit() { }

    static String exceededMessage(BigDecimal limit, BigDecimal remaining) {
        if (remaining.signum() <= 0) {
            return "You have reached your daily card limit of " + plain(limit) + " BHD.";
        }
        return "This amount exceeds your daily card limit. You can use up to " + plain(remaining) + " BHD today.";
    }

    private static String plain(BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }
}
