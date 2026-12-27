package bh.beyonmoney.cardsystem.service;

/** The card is the one the customer uses now; oldCardMasked is filled only when the request was made for a replaced card. */
public record TeamRequestRow(
        String requestNo,
        String type,
        String customerName,
        String cardMasked,
        String cardStatus,
        String oldCardMasked,
        String reason,
        String createdBy,
        String createdAt,
        String status,
        String decision,
        boolean mine) {
}
