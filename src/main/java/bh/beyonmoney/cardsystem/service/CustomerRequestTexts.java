package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestType;

/**
 * The words a customer reads about a request. The status page and the chat message use the same sentences,
 * so they never disagree. Nothing here names a person or gives an internal reason.
 */
public final class CustomerRequestTexts {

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

    public static String message(RequestType type, RequestStatus status) {
        return switch (status) {
            case PENDING -> "We received your request. The team will start on it soon.";
            case IN_REVIEW -> "The team is checking your request now.";
            case WAITING_FOR_BALANCE -> "Your old card is closed. Please top up your wallet to cover the replacement fee, "
                    + "then tell us in the chat and your new card will be issued.";
            case EXECUTED -> switch (type) {
                case UNBLOCK -> "Your card is active again.";
                case CLOSE_REPLACE -> "Your old card is closed and a new card was issued.";
                case REFUND -> "Your payment was refunded to your wallet.";
            };
            case REJECTED -> "We could not complete this request. Please tell us in the chat if you need help.";
        };
    }

    /** The line sent into the chat when a request moves on. */
    public static String chatNotice(String requestNo, RequestType type, RequestStatus status) {
        return "Update on your request " + requestNo + ": " + message(type, status);
    }
}
