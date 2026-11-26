package bh.beyonmoney.cardsystem.service;

public record ChatQueueRow(
        String chatNumber,
        String typedName,
        String maskedCpr,
        String phone,
        boolean recordFound,
        String topic,
        long waitingMinutes) {
}