package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.RequestService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AgentRequestsController {

    private final RequestService requestService;

    public AgentRequestsController(RequestService requestService) {
        this.requestService = requestService;
    }

    @GetMapping("/agent/requests")
    public String myRequests(@RequestParam(defaultValue = "open") String status,
                             Authentication authentication,
                             Model model) {
        String filter = switch (status) {
            case "executed", "rejected", "all" -> status;
            default -> "open";
        };

        model.addAttribute("rows", requestService.mine(authentication.getName(), filter));
        model.addAttribute("filter", filter);
        model.addAttribute("activePage", "requests");
        return "agent-requests";
    }

    @GetMapping("/agent/requests/{requestNo}")
    public String request(@PathVariable String requestNo,
                          Authentication authentication,
                          Model model) {
        try {
            model.addAttribute("r", requestService.forAgent(requestNo, authentication.getName()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("activePage", "requests");
        return "agent-request";
    }
}