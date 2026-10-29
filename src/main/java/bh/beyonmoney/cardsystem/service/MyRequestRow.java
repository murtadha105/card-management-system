package bh.beyonmoney.cardsystem.service;

public record MyRequestRow(
        String requestNo,
        String type,
        String customerName,
        String cardMasked,
        String team,
        String createdAt,
        String status) {
}