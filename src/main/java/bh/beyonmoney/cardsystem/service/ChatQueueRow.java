package bh.beyonmoney.cardsystem.service;

public record ChatQueueRow(
        String chatNumber,
        String typedName,
        String maskedCpr,
        String maskedPhone,
        boolean recordFound,
        String topic,
        long waitingMinutes) {
}