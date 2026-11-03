package bh.beyonmoney.cardsystem.service;

/** A chat that was just started: its number, and the secret key that only the customer's browser receives. */
public record StartedChat(String chatNumber, String accessKey) {
}
