package bh.beyonmoney.cardsystem.service;

public record ActiveChatRow(
        String chatNumber,
        String typedName,
        String topic,
        boolean recordFound,
        long activeMinutes) {
}
