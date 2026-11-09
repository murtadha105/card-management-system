package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AccessRequestService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class AdminModelAdvice {

    private final AccessRequestService accessRequestService;

    public AdminModelAdvice(AccessRequestService accessRequestService) {
        this.accessRequestService = accessRequestService;
    }

    @ModelAttribute("pendingRequests")
    public Long pendingRequests(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_SYSTEM_ADMIN"));
        return admin ? accessRequestService.countPending() : null;
    }
}