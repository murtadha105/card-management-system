package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.RequestStatusService;
import bh.beyonmoney.cardsystem.service.RequestStatusSession;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * "Where is my request?" for a customer who is not signed in. It is the second tab of the start page
 * (/chat/start), next to "Start a chat". The customer is checked with the registered mobile plus the CPR or
 * the registered email, and always comes back to that tab.
 */
@Controller
public class CustomerRequestStatusController {

    private static final String TAB = "redirect:/chat/start?tab=status";

    private final RequestStatusService statusService;
    private final RequestStatusSession statusSession;

    public CustomerRequestStatusController(RequestStatusService statusService, RequestStatusSession statusSession) {
        this.statusService = statusService;
        this.statusSession = statusSession;
    }

    /** The old address of the page now leads to its tab. */
    @GetMapping("/request-status")
    public String page() {
        return TAB;
    }

    @PostMapping("/request-status")
    public String check(@RequestParam String mobile,
                        @RequestParam String method,
                        @RequestParam String secret,
                        HttpServletRequest request,
                        HttpSession session,
                        RedirectAttributes redirect) {
        try {
            UUID customerId = statusService.verify(mobile, method, secret, request.getRemoteAddr());
            statusSession.remember(session, customerId);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("statusError", e.getMessage());
            redirect.addFlashAttribute("statusMethod", "email".equals(method) ? "email" : "cpr");
        }
        return TAB;
    }

    @PostMapping("/request-status/forget")
    public String forget(HttpSession session) {
        statusSession.forget(session);
        return TAB;
    }
}
