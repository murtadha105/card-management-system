package bh.beyonmoney.cardsystem.service;

import java.util.List;

/** The page of one request for the support agent who created it. The agent sees only the last 4 digits. */
public record AgentRequestDetail(
        String requestNo,
        String type,
        String typeLabel,
        String status,
        String team,
        String customerName,
        String customerRef,
        String cardMasked,
        String cardStatus,
        String reason,
        String reasonCategory,
        String decisionReason,
        String newCardMasked,
        String newCardExpiry,
        String feeCharged,
        String walletBalance,
        String nextStep,
        List<TimelineEntry> timeline) {
}
