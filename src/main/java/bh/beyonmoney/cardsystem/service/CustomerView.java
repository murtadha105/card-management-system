package bh.beyonmoney.cardsystem.service;

import java.math.BigDecimal;
import java.util.List;

public record CustomerView(
        String customerRef,
        String fullName,
        String maskedCpr,
        String mobile,
        String email,
        String since,
        List<CardLine> cards) {

    public record CardLine(String cardRef, String maskedNumber, String type, String expiry, String status,
                           BigDecimal walletBalance, String walletRef, List<TxLine> transactions) { }

    /** note: what the agent should know about a held payment; refundable: the agent may ask for a refund now. */
    public record TxLine(String reference, String type, BigDecimal amount, String status,
                         String merchantOrTerminal, String when, String note, boolean refundable,
                         BigDecimal balanceAfter) { }
}
