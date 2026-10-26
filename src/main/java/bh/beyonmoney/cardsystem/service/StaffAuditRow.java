package bh.beyonmoney.cardsystem.service;

public record StaffAuditRow(
        Long staffId,
        String fullName,
        String email,
        String role,
        String lastActivity) {
}
