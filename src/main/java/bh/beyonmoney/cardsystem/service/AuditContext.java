package bh.beyonmoney.cardsystem.service;

/**
 * What an audit line is about, when it is about a customer, a card, a request or a chat.
 * These ids fill the reference columns of audit_log, so the log can be searched by customer or card.
 */
public record AuditContext(Long customerId, Long cardId, Long requestId, Long chatId) {

    public static final AuditContext NONE = new AuditContext(null, null, null, null);

    public static AuditContext of(Long customerId, Long cardId, Long requestId, Long chatId) {
        return new AuditContext(customerId, cardId, requestId, chatId);
    }
}
