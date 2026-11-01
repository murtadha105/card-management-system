package bh.beyonmoney.cardsystem.service;

/** What happened after one PIN attempt was reported (used by the simulator to show the result). */
public record PinCheckResult(boolean counted, int wrongInWindow, int limit, boolean blocked, String message) {
}
