package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.RatingsExcelExport;
import bh.beyonmoney.cardsystem.service.RatingsService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** The ratings pages of the Operations Manager. They only read. They show no customer names or card numbers; the customers' comments appear with card numbers masked. */
@Controller
public class OperationsRatingsController {

    private final RatingsService ratingsService;

    public OperationsRatingsController(RatingsService ratingsService) {
        this.ratingsService = ratingsService;
    }

    @GetMapping("/operations/ratings/services")
    public String services(@RequestParam(required = false) String from,
                           @RequestParam(required = false) String to,
                           @RequestParam(required = false) String service,
                           @RequestParam(required = false) String rating,
                           Model model) {
        LocalDate[] range = range(from, to, model);
        model.addAttribute("r", ratingsService.services(range[0], range[1], service, rating));
        model.addAttribute("comments", ratingsService.comments(range[0], range[1], service, null, rating));
        model.addAttribute("fromDate", range[0]);
        model.addAttribute("toDate", range[1]);
        model.addAttribute("service", service == null ? "" : service);
        model.addAttribute("rating", rating == null ? "" : rating);
        model.addAttribute("serviceNames", ratingsService.serviceNames());
        model.addAttribute("activePage", "service-ratings");
        return "ratings-services";
    }

    @GetMapping("/operations/ratings/employees")
    public String employees(@RequestParam(required = false) String from,
                            @RequestParam(required = false) String to,
                            @RequestParam(required = false) UUID employee,
                            @RequestParam(required = false) String rating,
                            Model model) {
        LocalDate[] range = range(from, to, model);
        model.addAttribute("r", ratingsService.employees(range[0], range[1], employee, rating));
        model.addAttribute("comments", ratingsService.comments(range[0], range[1], null, employee, rating));
        model.addAttribute("fromDate", range[0]);
        model.addAttribute("toDate", range[1]);
        model.addAttribute("employee", employee);
        model.addAttribute("rating", rating == null ? "" : rating);
        model.addAttribute("employeeOptions", ratingsService.employees());
        model.addAttribute("activePage", "employee-ratings");
        return "ratings-employees";
    }

    @GetMapping("/operations/ratings/services.xlsx")
    public ResponseEntity<byte[]> servicesExcel(@RequestParam(required = false) String from,
                                                @RequestParam(required = false) String to,
                                                @RequestParam(required = false) String service,
                                                @RequestParam(required = false) String rating) {
        LocalDate[] range = range(from, to, null);
        String filters = filters("Service", blank(service) ? null : service, rating);
        return excel("service-ratings", range, RatingsExcelExport.workbook("Service ratings", "Service", filters,
                ratingsService.services(range[0], range[1], service, rating)));
    }

    @GetMapping("/operations/ratings/employees.xlsx")
    public ResponseEntity<byte[]> employeesExcel(@RequestParam(required = false) String from,
                                                 @RequestParam(required = false) String to,
                                                 @RequestParam(required = false) UUID employee,
                                                 @RequestParam(required = false) String rating) {
        LocalDate[] range = range(from, to, null);
        String name = employee == null ? null : ratingsService.employees().stream()
                .filter(e -> employee.equals(e.getId())).map(e -> e.getFullName()).findFirst().orElse(null);
        return excel("employee-ratings", range, RatingsExcelExport.workbook("Employee ratings", "Employee",
                filters("Employee", name, rating), ratingsService.employees(range[0], range[1], employee, rating)));
    }

    /** The filters of the page in words, for the first sheet of the report. */
    private String filters(String label, String chosen, String rating) {
        return label + ": " + (chosen == null ? "All" : chosen) + "   ·   Rating: " + (blank(rating) ? "All" : ("low".equals(rating) ? "1–2 stars" : rating));
    }

    private boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private ResponseEntity<byte[]> excel(String name, LocalDate[] range, byte[] content) {
        String file = name + "_" + range[0] + "_to_" + range[1] + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(content);
    }

    /**
     * The chosen days: by default the last 7 days. A date that cannot be read falls back to the default, and a
     * From date after the To date is replaced too, with a notice on the page.
     */
    private LocalDate[] range(String from, String to, Model model) {
        LocalDate toDate = parse(to, LocalDate.now());
        LocalDate fromDate = parse(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            fromDate = toDate.minusDays(6);
            if (model != null) {
                model.addAttribute("notice", "The From date was after the To date, so the last 7 days up to the To date are shown.");
            }
        }
        return new LocalDate[]{fromDate, toDate};
    }

    private LocalDate parse(String text, LocalDate fallback) {
        try {
            return text == null || text.isBlank() ? fallback : LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }
}
