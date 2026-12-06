package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestType;

/**
 * The words a customer reads about a request. The status page and the chat message use the same sentences,
 * so they never disagree. Nothing here names a person or gives an internal reason.
 */
public final class CustomerRequestTexts {

    /** What the employee actually decided, kept as the decision reason of the request. */
    public static final String DECIDED_UNBLOCK = "Card unblocked";
    public static final String DECIDED_CLOSE_ONLY = "Card closed, no replacement";
    public static final String DECIDED_REPLACE = "Executed";
    /** Set by the system, never typed by an employee: a newer request for the same card made this one pointless. */
    public static final String DECIDED_SUPERSEDED = "Replaced by a newer request for the same card";

    private CustomerRequestTexts() { }

    public static String title(RequestType type) {
        return switch (type) {
            case UNBLOCK -> "Unblock card";
            case CLOSE_REPLACE -> "Close and replace card";
            case REFUND -> "Refund of a payment";
        };
    }

    public static String statusLabel(RequestStatus status) {
        return switch (status) {
            case PENDING -> "Received";
            case IN_REVIEW -> "In review";
            case WAITING_FOR_BALANCE -> "Waiting for you";
            case EXECUTED -> "Completed";
            case REJECTED -> "Not approved";
        };
    }

    public static String tone(RequestStatus status) {
        return switch (status) {
            case PENDING, IN_REVIEW -> "in";
            case WAITING_FOR_BALANCE -> "warn";
            case EXECUTED -> "ok";
            case REJECTED -> "no";
        };
    }

    public static String message(RequestType type, RequestStatus status, String decision) {
        return switch (status) {
            case PENDING -> "We received your request. The team will start on it soon.";
            case IN_REVIEW -> "The team is checking your request now.";
            case WAITING_FOR_BALANCE -> "Your old card is closed. Please top up your wallet to cover the replacement fee, "
                    + "then tell us in the chat and your new card will be issued.";
            case EXECUTED -> executedMessage(type, decision);
            case REJECTED -> DECIDED_SUPERSEDED.equals(decision)
                    ? "This request was replaced by your newer request for the same card."
                    : "We could not complete this request. Please tell us in the chat if you need help.";
        };
    }

    /** The employee may decide differently from the type of the request, so the decision comes first. */
    private static String executedMessage(RequestType type, String decision) {
        if (DECIDED_CLOSE_ONLY.equals(decision)) {
            return "Your card is closed. No new card was issued.";
        }
        if (DECIDED_UNBLOCK.equals(decision)) {
            return "Your card is active again.";
        }
        if (DECIDED_REPLACE.equals(decision)) {
            return "Your old card is closed and a new card was issued.";
        }
        return switch (type) {
            case UNBLOCK -> "Your card is active again.";
            case CLOSE_REPLACE -> "Your old card is closed and a new card was issued.";
            case REFUND -> "Your payment was refunded to your wallet.";
        };
    }

    /** The line sent into the chat when a request moves on. */
    public static String chatNotice(String requestNo, RequestType type, RequestStatus status, String decision) {
        return "Update on your request " + requestNo + ": " + message(type, status, decision);
    }
}
