package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AuditSearchService;
import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.service.StaffAuditRow;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.service.OperationsPeriod;
import bh.beyonmoney.cardsystem.service.OperationsService;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The Operations Manager's pages. They only read: there is no button that changes a request. */
@Controller
public class OperationsController {

    private final OperationsService operationsService;
    private final AuditSearchService auditSearchService;
    private final AuditService auditService;

    public OperationsController(OperationsService operationsService,
                                AuditSearchService auditSearchService,
                                AuditService auditService) {
        this.operationsService = operationsService;
        this.auditSearchService = auditSearchService;
        this.auditService = auditService;
    }

    @GetMapping("/operations")
    public String dashboard(@RequestParam(defaultValue = "week") String period, Model model) {
        OperationsPeriod chosen = OperationsPeriod.of(period);
        model.addAttribute("d", operationsService.dashboard(chosen));
        model.addAttribute("periods", OperationsPeriod.values());
        model.addAttribute("activePage", "dashboard");
        return "operations";
    }

    /** The requests of the chosen period as a CSV file. Taking a copy of the data is recorded. */
    @GetMapping("/operations/requests.csv")
    public ResponseEntity<byte[]> requestsCsv(@RequestParam(defaultValue = "week") String period) {
        OperationsPeriod chosen = OperationsPeriod.of(period);
        String csv = operationsService.requestsCsv(chosen, LocalDateTime.now());
        auditService.logCurrentUser(AuditAction.REQUESTS_EXPORTED,
                "Exported the request list (" + chosen.getLabel() + ")");
        String file = "requests_" + chosen.getCode() + "_" + LocalDate.now() + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    /** One department of the audit landing page: its name and the employees in it, one line each. */
    public record Section(String title, List<StaffAuditRow> rows) { }

    /** The audit log landing page, like the System Admin's: every account on its own line, under its department. */
    @GetMapping("/operations/audit")
    public String auditAccounts(Model model) {
        Map<String, List<StaffAuditRow>> byRole = new LinkedHashMap<>();
        for (Role role : List.of(Role.SUPPORT_AGENT, Role.CARDS_TEAM, Role.FRAUD_MANAGER,
                Role.OPERATIONS_MANAGER, Role.SYSTEM_ADMIN)) {
            byRole.put(role.name(), new ArrayList<>());
        }
        for (StaffAuditRow row : auditService.staffOverview()) {
            byRole.computeIfAbsent(row.role(), key -> new ArrayList<>()).add(row);
        }
        List<Section> sections = new ArrayList<>();
        byRole.forEach((role, rows) -> {
            if (!rows.isEmpty()) {
                sections.add(new Section(Role.valueOf(role).getLabel(), rows));
            }
        });
        model.addAttribute("sections", sections);
        // The links of this page look back a year, so an account's whole history is there.
        model.addAttribute("wideFrom", LocalDate.now().minusDays(365));
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("systemFilter", AuditSearchService.SYSTEM);
        model.addAttribute("activePage", "audit");
        return "operations-audit-accounts";
    }

    /** The audit log for oversight: read-only, filtered by date, staff member, action and customer or card. */
    @GetMapping("/operations/audit/search")
    public String audit(@RequestParam(required = false) String from,
                        @RequestParam(required = false) String to,
                        @RequestParam(required = false) UUID staff,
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
