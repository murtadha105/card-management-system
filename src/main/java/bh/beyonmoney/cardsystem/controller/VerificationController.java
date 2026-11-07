package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.service.ChatWorkspace;
import bh.beyonmoney.cardsystem.service.CustomerService;
import bh.beyonmoney.cardsystem.service.VerificationOutcome;
import bh.beyonmoney.cardsystem.service.VerificationService;
import bh.beyonmoney.cardsystem.service.VerifiedCustomers;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import jakarta.servlet.http.HttpSession;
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

@Controller
public class VerificationController {

    private final CustomerService customerService;
    private final ChatService chatService;
    private final VerificationService verificationService;
    private final VerifiedCustomers verifiedCustomers;
    private final AuditService auditService;

    public VerificationController(CustomerService customerService,
                                  ChatService chatService,
                                  VerificationService verificationService,
                                  VerifiedCustomers verifiedCustomers,
                                  AuditService auditService) {
        this.customerService = customerService;
        this.chatService = chatService;
        this.verificationService = verificationService;
        this.verifiedCustomers = verifiedCustomers;
        this.auditService = auditService;
    }

    @GetMapping("/agent/customers/{ref}/verify")
    public String page(@PathVariable String ref, Model model) {
        model.addAttribute("facts", customerService.verificationFacts(ref)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "verify";
    }

    @PostMapping("/agent/customers/{ref}/verify")
    public String submit(@PathVariable String ref,
                         @RequestParam String dob,
                         @RequestParam String address,
                         @RequestParam String email,
                         @RequestParam String lastTransaction,
                         @RequestParam String mobile,
                         HttpSession session,
                         Model model) {
        VerificationOutcome outcome =
                evaluate(ref, null, dob, address, email, lastTransaction, mobile, session);

        if (outcome == VerificationOutcome.VERIFIED) {
            return "redirect:/agent/customers/" + ref;
        }
        model.addAttribute("facts", customerService.verificationFacts(ref)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("outcome", outcome.name());
        return "verify";
    }

    @PostMapping("/agent/chats/{chatNumber}/verify")
    public String submitForChat(@PathVariable String chatNumber,
                                @RequestParam String dob,
                                @RequestParam String address,
                                @RequestParam String email,
                                @RequestParam String lastTransaction,
                                @RequestParam String mobile,
                                HttpSession session,
                                Authentication authentication,
                                RedirectAttributes redirect) {
        ChatWorkspace chat = chatService.workspace(chatNumber, authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (chat.customerRef() == null || !"ACTIVE".equals(chat.status())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        VerificationOutcome outcome =
                evaluate(chat.customerRef(), chatNumber, dob, address, email, lastTransaction, mobile, session);
        redirect.addFlashAttribute("outcome", outcome.name());
        return "redirect:/agent/chats/" + chatNumber;
    }

    private VerificationOutcome evaluate(String ref, String chatNumber,
                                         String dob, String address, String email,
                                         String lastTransaction, String mobile,
                                         HttpSession session) {
        String[] others = {address, email, lastTransaction, mobile};
        int correct = 0;
        int wrong = 0;
        int skipped = 0;
        for (String answer : others) {
            switch (answer) {
                case "MATCH" -> correct++;
                case "NO_MATCH" -> wrong++;
                case "SKIP" -> skipped++;
                default -> { }
            }
        }

        boolean dobChecked = dob.equals("MATCH") || dob.equals("NO_MATCH");
        boolean dobCorrect = dob.equals("MATCH");

        VerificationOutcome outcome =
                verificationService.decide(dobChecked, dobCorrect, mobile, correct, wrong, skipped);

        String summary = "DOB " + (dobChecked ? (dobCorrect ? "ok" : "wrong") : "not asked")
                + ", correct " + correct + ", wrong " + wrong + ", skipped " + skipped
                + ", customer " + ref + (chatNumber == null ? "" : ", chat " + chatNumber);

        if (outcome == VerificationOutcome.VERIFIED) {
            verifiedCustomers.markVerified(session, ref);
            if (chatNumber != null) {
                verifiedCustomers.markVerified(session, "chat:" + chatNumber);
            }
            auditService.logCurrentUser(AuditAction.VERIFICATION_PASSED, summary);
        } else if (outcome == VerificationOutcome.FAILED) {
            auditService.logCurrentUser(AuditAction.VERIFICATION_FAILED, summary);
        }
        return outcome;
    }
}
