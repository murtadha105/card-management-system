package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Remembers, for this browser visit only, which customer passed the request-status check, so the page can be
 * refreshed without typing the details again. It forgets after a while or when the customer closes it.
 */
@Component
public class RequestStatusSession {

    static final Duration VALID_FOR = Duration.ofMinutes(20);
    private static final String CUSTOMER = "requestStatus.customerId";
    private static final String CHECKED_AT = "requestStatus.checkedAt";

    public void remember(HttpSession session, UUID customerId) {
        session.setAttribute(CUSTOMER, customerId);
        session.setAttribute(CHECKED_AT, LocalDateTime.now());
    }

    /** The checked customer of this visit, or null when nobody checked or the check is too old. */
    public UUID customerId(HttpSession session) {
        Object id = session.getAttribute(CUSTOMER);
        Object at = session.getAttribute(CHECKED_AT);
        if (!(id instanceof UUID customerId) || !(at instanceof LocalDateTime checkedAt)) {
            return null;
        }
        if (checkedAt.plus(VALID_FOR).isBefore(LocalDateTime.now())) {
            forget(session);
            return null;
        }
        return customerId;
    }

    public void forget(HttpSession session) {
        session.removeAttribute(CUSTOMER);
        session.removeAttribute(CHECKED_AT);
    }
}
