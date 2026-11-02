package bh.beyonmoney.cardsystem.service;

import java.math.BigDecimal;

/** The answer of the demo merchant to one payment. */
public record PurchaseResult(boolean approved, String message, BigDecimal balanceAfter) {
}
