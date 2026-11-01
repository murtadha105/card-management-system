package bh.beyonmoney.cardsystem.service;

import java.math.BigDecimal;

/** The answer of the ATM simulator to one withdrawal. */
public record AtmResult(boolean approved, boolean blocked, String message, BigDecimal balanceAfter) {
}
