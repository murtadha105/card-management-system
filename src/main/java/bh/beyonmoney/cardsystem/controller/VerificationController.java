package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.service.CustomerService;
import bh.beyonmoney.cardsystem.service.VerificationOutcome;
import bh.beyonmoney.cardsystem.service.VerificationService;
import bh.beyonmoney.cardsystem.service.VerifiedCustomers;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class VerificationController {

    private final CustomerService customerService;
    private final VerificationService verificationService;
    private final VerifiedCustomers verifiedCustomers;
    private final AuditService auditService;

    public VerificationController(CustomerService customerService,
                                  VerificationService verificationService,
                                  VerifiedCustomers verifiedCustomers,
                                  AuditService auditService) {
        this.customerService = customerService;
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
                verificationService.decide(dobChecked, dobCorrect, correct, wrong, skipped);

        String summary = "DOB " + (dobChecked ? (dobCorrect ? "ok" : "wrong") : "not asked")
                + ", correct " + correct + ", wrong " + wrong + ", skipped " + skipped
                + ", customer " + ref;

        if (outcome == VerificationOutcome.VERIFIED) {
            verifiedCustomers.markVerified(session, ref);
            auditService.logCurrentUser(AuditAction.VERIFICATION_PASSED, summary);
            return "redirect:/agent/customers/" + ref;
        }

        if (outcome == VerificationOutcome.FAILED) {
            auditService.logCurrentUser(AuditAction.VERIFICATION_FAILED, summary);
        }
        model.addAttribute("facts", customerService.verificationFacts(ref)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        model.addAttribute("outcome", outcome.name());
        return "verify";
    }



}