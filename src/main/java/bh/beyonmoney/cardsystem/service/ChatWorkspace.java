package bh.beyonmoney.cardsystem.service;

public record ChatWorkspace(
        String chatNumber,
        String typedName,
        String maskedCpr,
        String maskedPhone,
        String topic,
        boolean recordFound,
        String status,
        String customerRef,
        String startedAt,
        String acceptedAt) {
}
