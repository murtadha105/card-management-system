package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.AccessRequestType;

public record AccessRequestView(
        UUID id,
        String fullName,
        String email,
        String phone,
        String roleLabel,
        AccessRequestType type,
        String requesterNote,
        String reason,
        String accessStatus,
        String requestedAt,
        String decision,
        String decidedBy,
        String decidedAt,
        String adminNote) {
}