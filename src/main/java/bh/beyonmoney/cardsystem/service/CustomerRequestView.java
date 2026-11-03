package bh.beyonmoney.cardsystem.service;

/**
 * One request as the customer sees it: plain words, no staff names, no internal reasons.
 * tone: in (being worked on), ok (done), warn (needs the customer) or no (not approved).
 */
public record CustomerRequestView(
        String requestNo,
        String title,
        String card,
        String sentAt,
        String status,
        String tone,
        boolean received,
        boolean inReview,
        boolean finished,
        String finalStep,
        String message,
        String finishedAt) {
}
