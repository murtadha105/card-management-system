package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

public record StaffAuditRow(
        UUID staffId,
        String fullName,
        String email,
        String role,
        String lastActivity) {
}
