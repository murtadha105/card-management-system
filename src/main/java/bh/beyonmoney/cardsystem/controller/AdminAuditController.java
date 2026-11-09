package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AuditService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class AdminAuditController {

    private final AuditService auditService;

    public AdminAuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/admin/audit")
    public String staffList(Model model) {
        model.addAttribute("staffRows", auditService.staffOverview());
        model.addAttribute("activePage", "audit");
        return "admin-audit";
    }

    @GetMapping("/admin/audit/all")
    public String all(Model model) {
        model.addAttribute("entries", auditService.recent());
        model.addAttribute("heading", "All activity");
        model.addAttribute("subtitle", "The latest 100 recorded actions of every account.");
        model.addAttribute("activePage", "audit");
        return "admin-audit-entries";
    }

    @GetMapping("/admin/audit/system")
    public String system(Model model) {
        model.addAttribute("entries", auditService.forSystem());
        model.addAttribute("heading", "System actions");
        model.addAttribute("subtitle", "Actions the system took by itself, such as locking an account. Latest 100.");
        model.addAttribute("activePage", "audit");
        return "admin-audit-entries";
    }

    @GetMapping("/admin/audit/staff/{id}")
    public String forStaff(@PathVariable UUID id, Model model) {
        String name = auditService.staffName(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("entries", auditService.forStaff(id));
        model.addAttribute("heading", name);
        model.addAttribute("subtitle", "Every recorded action of this account. Latest 100.");
        model.addAttribute("activePage", "audit");
        return "admin-audit-entries";
    }
}
