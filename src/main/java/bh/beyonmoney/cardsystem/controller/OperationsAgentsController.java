package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;

import bh.beyonmoney.cardsystem.service.AgentActivityService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;

/** The Operations Manager looks at what each support agent did. Read-only, and every chat opened is audited. */
@Controller
public class OperationsAgentsController {

    private final AgentActivityService agentActivityService;

    public OperationsAgentsController(AgentActivityService agentActivityService) {
        this.agentActivityService = agentActivityService;
    }

    @GetMapping("/operations/agents")
    public String agents(@RequestParam(required = false) String from,
                         @RequestParam(required = false) String to,
                         @RequestParam(required = false) UUID agent,
                         Model model) {
        LocalDate toDate = parse(to, LocalDate.now());
        LocalDate fromDate = parse(from, toDate.minusDays(6));
        if (fromDate.isAfter(toDate)) {
            fromDate = toDate.minusDays(6);
            model.addAttribute("notice", "The From date was after the To date, so the last 7 days up to the To date are shown.");
        }
        model.addAttribute("o", agentActivityService.overview(fromDate, toDate, agent));
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("activePage", "agents");
        return "operations-agents";
    }

    /** A finished chat, for reading only. A chat that is still going or does not exist is a plain 404. */
    @GetMapping("/operations/agents/chat/{chatNumber}")
    public String chat(@PathVariable String chatNumber, Model model) {
        model.addAttribute("t", agentActivityService.open(chatNumber)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("activePage", "agents");
        return "operations-chat";
    }

    private LocalDate parse(String text, LocalDate fallback) {
        try {
            return text == null || text.isBlank() ? fallback : LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            return fallback;
        }
    }
}
