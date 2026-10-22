package bh.beyonmoney.cardsystem.service;

public record AuditLogView(
        String time,
        String actor,
        String role,
        String action,
        String details,
        String ipAddress,
        String device) {
}
