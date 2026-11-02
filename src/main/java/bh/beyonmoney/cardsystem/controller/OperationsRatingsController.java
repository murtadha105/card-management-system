package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.RatingsReport;
import bh.beyonmoney.cardsystem.service.RatingsService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** The ratings pages of the Operations Manager. They only read, and they show no customer data. */
@Controller
public class OperationsRatingsController {

    private final RatingsService ratingsService;

    public OperationsRatingsController(RatingsService ratingsService) {
        this.ratingsService = ratingsService;
    }

    @GetMapping("/operations/ratings/services")
    public String services(@RequestParam(required = false) String from,
                           @RequestParam(required = false) String to,
                           @RequestParam(required = false) String department,
                           @RequestParam(required = false) String service,
                           @RequestParam(required = false) String rating,
                           Model model) {
        LocalDate[] range = range(from, to, model);
        model.addAttribute("r", ratingsService.services(range[0], range[1], department, service, rating));
        model.addAttribute("fromDate", range[0]);
        model.addAttribute("toDate", range[1]);
        model.addAttribute("department", department == null ? "" : department);
        model.addAttribute("service", service == null ? "" : service);
        model.addAttribute("rating", rating == null ? "" : rating);
        model.addAttribute("serviceNames", ratingsService.serviceNames());
        model.addAttribute("activePage", "service-ratings");
        return "ratings-services";
    }

    @GetMapping("/operations/ratings/employees")
    public String employees(@RequestParam(required = false) String from,
                            @RequestParam(required = false) String to,
                            @RequestParam(required = false) Long employee,
                            @RequestParam(required = false) String rating,
                            Model model) {
        LocalDate[] range = range(from, to, model);
        model.addAttribute("r", ratingsService.employees(range[0], range[1], employee, rating));
        model.addAttribute("fromDate", range[0]);
        model.addAttribute("toDate", range[1]);
        model.addAttribute("employee", employee);
        model.addAttribute("rating", rating == null ? "" : rating);
        model.addAttribute("employeeOptions", ratingsService.employees());
        model.addAttribute("activePage", "employee-ratings");
        return "ratings-employees";
    }

    @GetMapping("/operations/ratings/services.csv")
    public ResponseEntity<byte[]> servicesCsv(@RequestParam(required = false) String from,
                                              @RequestParam(required = false) String to,
                                              @RequestParam(required = false) String department,
                                              @RequestParam(required = false) String service,
                                              @RequestParam(required = false) String rating) {
        LocalDate[] range = range(from, to, null);
        return csv("service-ratings", ratingsService.csv(ratingsService.services(range[0], range[1], department, service, rating)));
    }

    @GetMapping("/operations/ratings/employees.csv")
    public ResponseEntity<byte[]> employeesCsv(@RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to,
                                               @RequestParam(required = false) Long employee,
                                               @RequestParam(required = false) String rating) {
        LocalDate[] range = range(from, to, null);
        return csv("employee-ratings", ratingsService.csv(ratingsService.employees(range[0], range[1], employee, rating)));
    }

    private ResponseEntity<byte[]> csv(String name, String content) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(content.getBytes(StandardCharsets.UTF_8));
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
