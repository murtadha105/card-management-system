package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AuditService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminAuditController {

    private final AuditService auditService;

    public AdminAuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/admin/audit")
    public String list(Model model) {
        model.addAttribute("entries", auditService.recent());
        model.addAttribute("activePage", "audit");
        return "admin-audit";
    }
}
