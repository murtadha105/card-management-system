package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.CardRepository;
import bh.beyonmoney.cardsystem.repository.CardRequestRepository;
import bh.beyonmoney.cardsystem.repository.CustomerRepository;
import bh.beyonmoney.cardsystem.staff.Card;
import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.Customer;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * "Where is my request?" for a customer who is not signed in. The customer proves who they are with the
 * registered mobile number plus the CPR or the registered email. A wrong detail always gets the same
 * answer, so the page cannot be used to find out who is a customer, and wrong tries are limited.
 */
@Service
public class RequestStatusService {

    public static final String NOT_FOUND = "We could not find requests with these details. Check them and try again.";
    public static final String TOO_MANY = "Too many tries. Please wait 15 minutes and try again.";
    private static final int SHOWN = 10;

    private final CustomerRepository customers;
    private final CardRequestRepository requests;
    private final CardRepository cards;
    private final AttemptLimiter limiter;

    public RequestStatusService(CustomerRepository customers,
                                CardRequestRepository requests,
                                CardRepository cards,
                                AttemptLimiter limiter) {
        this.customers = customers;
        this.requests = requests;
        this.cards = cards;
        this.limiter = limiter;
    }

    /**
     * Checks the details and returns the customer's id. method is "cpr" or "email". clientKey is where the
     * request came from. Nothing typed here is stored or written to the audit log.
     */
    @Transactional(readOnly = true)
    public UUID verify(String mobile, String method, String secret, String clientKey) {
        String mobileDigits = normalizeMobile(mobile);
        String clientLimit = "client:" + clientKey;
        String mobileLimit = "mobile:" + mobileDigits;

        if (limiter.isBlocked(clientLimit) || limiter.isBlocked(mobileLimit)) {
            throw new IllegalArgumentException(TOO_MANY);
        }

        Customer customer = mobileDigits.isEmpty() ? null : customers.findByMobile(mobileDigits).orElse(null);
        if (customer == null || !secretMatches(customer, method, secret)) {
            limiter.recordFailure(clientLimit);
            limiter.recordFailure(mobileLimit);
            throw new IllegalArgumentException(NOT_FOUND);
        }
        // The address counter is not cleared: one valid login must not buy more guesses at other customers.
        limiter.clear(mobileLimit);
        return customer.getId();
    }

    /** The latest requests of a customer, newest first, in the customer's words. */
    @Transactional(readOnly = true)
    public List<CustomerRequestView> requestsOf(UUID customerId) {
        DateTimeFormatter when = DateTimeFormatter.ofPattern("dd MMM HH:mm", Locale.ENGLISH);
        return requests.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .limit(SHOWN)
                .map(r -> view(r, when))
                .toList();
    }

    private CustomerRequestView view(CardRequest r, DateTimeFormatter when) {
        RequestStatus status = r.getStatus();
        boolean finished = status == RequestStatus.EXECUTED || status == RequestStatus.REJECTED;
        String card = cards.findById(r.getCardId()).map(Card::getLast4).map(l -> "•••• " + l).orElse("");
        return new CustomerRequestView(
                r.getRequestNo(),
                CustomerRequestTexts.title(r.getRequestType()),
                card,
                r.getCreatedAt() == null ? "" : r.getCreatedAt().format(when),
                CustomerRequestTexts.statusLabel(status),
                CustomerRequestTexts.tone(status),
                true,
                status != RequestStatus.PENDING,
                finished,
                status == RequestStatus.REJECTED ? "Not approved" : "Completed",
                CustomerRequestTexts.message(r.getRequestType(), status, r.getDecisionReason()),
                finished && r.getDecidedAt() != null ? r.getDecidedAt().format(when) : "");
    }

    private boolean secretMatches(Customer customer, String method, String secret) {
        String clean = secret == null ? "" : secret.trim();
        if ("cpr".equals(method)) {
            return same(customer.getCpr(), clean.replaceAll("[\\s-]", ""));
        }
        if ("email".equals(method)) {
            return same(customer.getEmail().toLowerCase(Locale.ROOT), clean.toLowerCase(Locale.ROOT));
        }
        return false;
    }

    /** Compares in constant time, so the time taken does not tell how much of a guess was right. */
    private boolean same(String expected, String given) {
        if (expected == null || given.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }

    /** 33123456, +973 3312 3456 and 3312-3456 are the same number; anything else is not a mobile. */
    static String normalizeMobile(String mobile) {
        String digits = mobile == null ? "" : mobile.replaceAll("[\\s-]", "");
        if (digits.startsWith("+973")) {
            digits = digits.substring(4);
        }
        return digits.matches("\\d{8}") ? digits : "";
    }
}
