package bh.beyonmoney.cardsystem.service;

/**
 * What the support agent sees about an automatically blocked card. The reason is a category only and the
 * rule limits are never part of this object: the agent sees what happened, not the thresholds.
 */
public record BlockedCardView(
        String chatNumber,
        String cardRef,
        String cardMasked,
        String cardLine,
        String statusLabel,
        boolean fraudBlock,
        String reason,
        String limit,
        String whatHappened,
        String total,
        String blockedAt,
        String routedTo) {
}
