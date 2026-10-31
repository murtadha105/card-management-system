package bh.beyonmoney.cardsystem.service;

public record TeamRequestRow(
        String requestNo,
        String type,
        String customerName,
        String cardMasked,
        String cardStatus,
        String reason,
        String createdBy,
        String createdAt,
        String status,
        String decision,
        boolean mine) {
}
