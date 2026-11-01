package bh.beyonmoney.cardsystem.service;

/** One line of the request timeline shown to staff. */
public record TimelineEntry(String when, String status, String who, String note) {
}
