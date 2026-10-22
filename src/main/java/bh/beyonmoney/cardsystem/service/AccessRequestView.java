package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.AccessRequestType;

public record AccessRequestView(
        Long id,
        String fullName,
        String email,
        String phone,
        String roleLabel,
        AccessRequestType type,
        String requesterNote,
        String reason,
        String accessStatus,
        String requestedAt) {
}