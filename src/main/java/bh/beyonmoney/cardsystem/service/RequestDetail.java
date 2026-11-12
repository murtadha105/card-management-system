package bh.beyonmoney.cardsystem.service;

import java.util.List;

/** Everything the Cards / Fraud team sees on one request page. Nothing here is an internal id. */
public record RequestDetail(
        String requestNo,
        String type,
        String typeLabel,
        String status,
        String reason,
        String reasonCategory,
        String createdBy,
        String createdAt,
        String decisionReason,
        String customerName,
        String customerRef,
        String customerCpr,
        String customerMobile,
        String cardMasked,
        String cardProduct,
        String cardStatus,
        String cardExpiry,
        boolean cardExpired,
        String lastUsed,
        String walletBalance,
        String fee,
        boolean showFee,
        boolean enoughBalance,
        String newCardMasked,
        String newCardExpiry,
        String feeCharged,
        String heldPayment,
        List<CustomerView.TxLine> transactions,
        List<TimelineEntry> timeline,
        List<String> afterExecution,
        boolean mine) {
}
