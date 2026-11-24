package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AccessRequestService;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller
public class AdminRequestController {

    private final AccessRequestService accessRequestService;

    public AdminRequestController(AccessRequestService accessRequestService) {
        this.accessRequestService = accessRequestService;
    }

    @GetMapping("/admin/requests")
    public String list(@RequestParam(defaultValue = "pending") String status, Authentication authentication,
                       Model model) {
        String tab = status.toLowerCase();
        switch (tab) {
            case "approved" -> model.addAttribute("requests",
                    accessRequestService.listDecided(AccessRequestStatus.APPROVED));
            case "rejected" -> model.addAttribute("requests",
                    accessRequestService.listDecided(AccessRequestStatus.REJECTED));
            default -> {
                tab = "pending";
                model.addAttribute("requests", accessRequestService.listPending());
            }
        }
        model.addAttribute("tab", tab);
        model.addAttribute("me", authentication.getName());
        model.addAttribute("activePage", "requests");
        return "admin-requests";
    }

    @PostMapping("/admin/requests/{id}/approve")
    public String approve(@PathVariable UUID id,
                          @RequestParam(required = false) String note,
                          @RequestParam(defaultValue = "true") boolean sendLink,
                          Authentication authentication,
                          RedirectAttributes redirect) {
        try {
            boolean noticeSent = accessRequestService.approve(id, authentication.getName(), note, sendLink);
            if (noticeSent) {
                redirect.addFlashAttribute("success", "Request approved");
            } else {
                redirect.addFlashAttribute("error",
                        "Account unlocked, but the notification email could not be sent. Please tell the employee by phone.");
            }
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/requests";
    }

    @PostMapping("/admin/requests/{id}/enable")
    public String enable(@PathVariable UUID id,
                         @RequestParam(required = false) String note,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        try {
            boolean noticeSent = accessRequestService.enableAndApprove(id, authentication.getName(), note);
            if (noticeSent) {
                redirect.addFlashAttribute("success", "Account enabled and the request approved");
            } else {
                redirect.addFlashAttribute("error",
                        "Account enabled, but the notification email could not be sent. Please tell the employee by phone.");
            }
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/requests";
    }

    @PostMapping("/admin/requests/{id}/reject")
    public String reject(@PathVariable UUID id,
                         @RequestParam(required = false) String note,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        try {
            accessRequestService.reject(id, authentication.getName(), note);
            redirect.addFlashAttribute("success", "Request rejected");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/requests";
    }
}