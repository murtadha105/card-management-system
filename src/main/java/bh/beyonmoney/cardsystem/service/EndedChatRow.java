package bh.beyonmoney.cardsystem.service;

public record EndedChatRow(
        String chatNumber,
        String typedName,
        String topic,
        boolean recordFound,
        String outcome,
        String endedAt) {
}
