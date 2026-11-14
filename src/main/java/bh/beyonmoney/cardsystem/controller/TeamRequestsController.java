package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.RequestNoticeService;
import bh.beyonmoney.cardsystem.service.RequestService;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The screen of the Cards team (/cards) and of the Fraud team manager (/fraud).
 * The team is always taken from the signed-in role, never from the address or the form.
 */
@Controller
public class TeamRequestsController {

    private final RequestService requestService;
    private final RequestNoticeService noticeService;
    private bh.beyonmoney.cardsystem.service.ChatDocumentService chatDocumentService;

    /** The customer photos (set by Spring; the constructor is left as it was). */
    @org.springframework.beans.factory.annotation.Autowired
    public void setChatDocumentService(bh.beyonmoney.cardsystem.service.ChatDocumentService chatDocumentService) {
        this.chatDocumentService = chatDocumentService;
    }

    public TeamRequestsController(RequestService requestService, RequestNoticeService noticeService) {
        this.noticeService = noticeService;
        this.requestService = requestService;
    }

    @GetMapping({"/cards", "/fraud"})
    public String list(@RequestParam(defaultValue = "open") String status,
                       Authentication authentication,
                       Model model) {
        RequestTeam team = teamOf(authentication);
        String filter = switch (status) {
            case "waiting", "executed", "rejected", "all" -> status;
            default -> "open";
        };
        model.addAttribute("rows", requestService.forTeam(team, authentication.getName(), filter));
        model.addAttribute("filter", filter);
        model.addAttribute("counts", requestService.teamCounts(team));
        model.addAttribute("teamLabel", team == RequestTeam.FRAUD_MANAGER ? "Fraud team" : "Cards team");
        model.addAttribute("basePath", basePath(team));
        return "team-requests";
    }

    @GetMapping({"/cards/requests/{requestNo}", "/fraud/requests/{requestNo}"})
    public String detail(@PathVariable String requestNo,
                         Authentication authentication,
                         Model model) {
        RequestTeam team = teamOf(authentication);
        try {
            model.addAttribute("r", requestService.detail(requestNo, team, authentication.getName()));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("documents", chatDocumentService == null ? java.util.List.of()
                : requestService.findForTeam(requestNo, team)
                        .map(r -> chatDocumentService.forRequest(r.getId())).orElse(java.util.List.of()));
        model.addAttribute("teamLabel", team == RequestTeam.FRAUD_MANAGER ? "Fraud team" : "Cards team");
        model.addAttribute("basePath", basePath(team));
        return "team-request";
    }

    @PostMapping({"/cards/requests/{requestNo}/claim", "/fraud/requests/{requestNo}/claim"})
    public String claim(@PathVariable String requestNo,
                        Authentication authentication,
                        RedirectAttributes redirect) {
        RequestTeam team = teamOf(authentication);
        if (!requestService.claim(requestNo, team, authentication.getName())) {
            redirect.addFlashAttribute("error", "This request was just opened by a colleague");
            return "redirect:" + basePath(team);
        }
        return "redirect:" + basePath(team) + "/requests/" + requestNo;
    }

    @PostMapping({"/cards/requests/{requestNo}/execute", "/fraud/requests/{requestNo}/execute"})
    public String execute(@PathVariable String requestNo,
                          @RequestParam(required = false) String action,
                          @RequestParam(required = false) String category,
                          @RequestParam(required = false) String categoryNote,
                          Authentication authentication,
                          RedirectAttributes redirect) {
        RequestTeam team = teamOf(authentication);
        try {
            redirect.addFlashAttribute("ok",
                    requestService.execute(requestNo, team, authentication.getName(), action, category, categoryNote));
            noticeService.tellCustomer(requestNo);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:" + basePath(team) + "/requests/" + requestNo;
    }

    @PostMapping({"/cards/requests/{requestNo}/reject", "/fraud/requests/{requestNo}/reject"})
    public String reject(@PathVariable String requestNo,
                         @RequestParam String reason,
                         Authentication authentication,
                         RedirectAttributes redirect) {
        RequestTeam team = teamOf(authentication);
        try {
            requestService.reject(requestNo, team, authentication.getName(), reason);
            redirect.addFlashAttribute("ok", "Request " + requestNo + " was rejected");
            noticeService.tellCustomer(requestNo);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:" + basePath(team) + "/requests/" + requestNo;
        }
        return "redirect:" + basePath(team);
    }

    @PostMapping({"/cards/requests/{requestNo}/release", "/fraud/requests/{requestNo}/release"})
    public String release(@PathVariable String requestNo,
                          @RequestParam String reason,
                          Authentication authentication,
                          RedirectAttributes redirect) {
        RequestTeam team = teamOf(authentication);
        try {
            requestService.release(requestNo, team, authentication.getName(), reason);
            redirect.addFlashAttribute("ok", "Request " + requestNo + " was released to the team. Open it to continue");
            return "redirect:" + basePath(team);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:" + basePath(team) + "/requests/" + requestNo;
        }
    }

    private RequestTeam teamOf(Authentication authentication) {
        boolean cards = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_CARDS_TEAM"));
        boolean fraud = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_FRAUD_MANAGER"));
        if (cards) {
            return RequestTeam.CARDS_TEAM;
        }
        if (fraud) {
            return RequestTeam.FRAUD_MANAGER;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    private String basePath(RequestTeam team) {
        return team == RequestTeam.FRAUD_MANAGER ? "/fraud" : "/cards";
    }
}
