package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AuditSearchService;
import bh.beyonmoney.cardsystem.service.OperationsPeriod;
import bh.beyonmoney.cardsystem.service.OperationsService;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** The Operations Manager's pages. They only read: there is no button that changes a request. */
@Controller
public class OperationsController {

    private final OperationsService operationsService;
    private final AuditSearchService auditSearchService;

    public OperationsController(OperationsService operationsService, AuditSearchService auditSearchService) {
        this.operationsService = operationsService;
        this.auditSearchService = auditSearchService;
    }

    @GetMapping("/operations")
    public String dashboard(@RequestParam(defaultValue = "week") String period, Model model) {
        OperationsPeriod chosen = OperationsPeriod.of(period);
        model.addAttribute("d", operationsService.dashboard(chosen));
        model.addAttribute("periods", OperationsPeriod.values());
        model.addAttribute("activePage", "dashboard");
        return "operations";
    }

    /** The audit log for oversight: read-only, filtered by date, staff member, action and customer or card. */
    @GetMapping("/operations/audit")
    public String audit(@RequestParam(required = false) String from,
                        @RequestParam(required = false) String to,
                        @RequestParam(required = false) Long staff,
                        @RequestParam(required = false) String action,
                        @RequestParam(required = false) String who,
                        Model model) {
        LocalDate toDate = parse(to, LocalDate.now());
        LocalDate fromDate = parse(from, toDate.minusDays(6));
        model.addAttribute("result", auditSearchService.search(fromDate, toDate, staff, action, who));
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("staffId", staff);
        model.addAttribute("action", action == null ? "" : action);
        model.addAttribute("who", who == null ? "" : who);
        model.addAttribute("staffOptions", auditSearchService.staffOptions());
        model.addAttribute("actions", AuditAction.values());
        model.addAttribute("limit", AuditSearchService.LIMIT);
        model.addAttribute("activePage", "audit");
        return "operations-audit";
    }

    /** A date typed in the address bar that cannot be read falls back to the default. */
    private LocalDate parse(String text, LocalDate fallback) {
        try {
            return text == null || text.isBlank() ? fallback : LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }
}
