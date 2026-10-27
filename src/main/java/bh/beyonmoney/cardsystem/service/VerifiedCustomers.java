package bh.beyonmoney.cardsystem.service;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class VerifiedCustomers {

    private static final String KEY = "verifiedCustomers";

    @SuppressWarnings("unchecked")
    public boolean isVerified(HttpSession session, String customerRef) {
        Set<String> verified = (Set<String>) session.getAttribute(KEY);
        return verified != null && verified.contains(customerRef);
    }

    @SuppressWarnings("unchecked")
    public void markVerified(HttpSession session, String customerRef) {
        Set<String> verified = (Set<String>) session.getAttribute(KEY);
        if (verified == null) {
            verified = new HashSet<>();
            session.setAttribute(KEY, verified);
        }
        verified.add(customerRef);
    }
}