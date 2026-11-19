package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AtmResult;
import bh.beyonmoney.cardsystem.service.AtmService;
import bh.beyonmoney.cardsystem.service.BlockRuleService;
import bh.beyonmoney.cardsystem.service.PinCheckResult;
import bh.beyonmoney.cardsystem.service.SimulatorState;
import jakarta.servlet.http.HttpSession;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

/**
 * The public ATM simulator for the demo. It plays the role of the ATM: it reports whether a PIN attempt
 * was right or wrong (no PIN is typed or sent) and asks for withdrawals. It exists only when
 * app.simulator.enabled is true, so it can be switched off completely outside the demo.
 */
@Controller
@ConditionalOnProperty(name = "app.simulator.enabled", havingValue = "true")
public class AtmController {

    private static final String UNLOCKED_CARD = "atm.unlockedCard";
    private static final String SELECTED_CARD = "selectedCard";

    private final AtmService atmService;
    private final BlockRuleService blockRuleService;

    public AtmController(AtmService atmService, BlockRuleService blockRuleService) {
        this.atmService = atmService;
        this.blockRuleService = blockRuleService;
    }

    @GetMapping("/atm")
    public String page(HttpSession session, Model model) {
        List<SimulatorState.Option> cards = atmService.cards();
        // The card travels as a flash attribute, so it lasts for one page load and a refresh starts again.
        String selected = (String) model.getAttribute(SELECTED_CARD);
        if (selected == null) {
            session.removeAttribute(UNLOCKED_CARD);
        }
        final String chosen = selected;
        boolean unlocked = chosen != null && chosen.equals(session.getAttribute(UNLOCKED_CARD));
        model.addAttribute("cards", cards);
        model.addAttribute("selected", chosen);
        model.addAttribute("selectedStatus", cards.stream()
                .filter(c -> c.cardRef().equals(chosen))
                .map(SimulatorState.Option::status)
                .findFirst().orElse(""));
        model.addAttribute("unlocked", unlocked);
        if (unlocked) {
            model.addAttribute("balance", atmService.balance(selected).toPlainString());
        }
        return "atm";
    }

    /** Inserting a card always starts without a PIN. */
    @PostMapping("/atm/select")
    public String select(@RequestParam String cardRef, HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(UNLOCKED_CARD);
        redirect.addFlashAttribute(SELECTED_CARD, cardRef);
        return "redirect:/atm";
    }

    @PostMapping("/atm/pin")
    public String pin(@RequestParam String cardRef,
                      @RequestParam boolean correct,
                      HttpSession session,
                      RedirectAttributes redirect) {
        // Once the PIN is accepted it is not asked again: the customer withdraws or ejects the card.
        if (cardRef.equals(session.getAttribute(UNLOCKED_CARD))) {
            redirect.addFlashAttribute("error", "The PIN was already accepted. Withdraw, or eject the card to start again.");
            redirect.addFlashAttribute(SELECTED_CARD, cardRef);
            return "redirect:/atm";
        }
        boolean blocked = false;
        try {
            PinCheckResult result = blockRuleService.recordPinAttempt(cardRef, correct);
            if (correct && result.counted()) {
                session.setAttribute(UNLOCKED_CARD, cardRef);
            } else {
                session.removeAttribute(UNLOCKED_CARD);
            }
            // Green for an accepted PIN, red for everything that failed.
            boolean accepted = correct && result.counted();
            blocked = result.blocked();
            redirect.addFlashAttribute(blocked ? "blockedMessage" : accepted ? "result" : "error", result.message());
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        // A wrong PIN keeps the card inserted for another try; a card that was just blocked is ejected, so the page
        // starts again from "Select card".
        if (!blocked) {
            redirect.addFlashAttribute(SELECTED_CARD, cardRef);
        }
        return "redirect:/atm";
    }

    @PostMapping("/atm/withdraw")
    public String withdraw(@RequestParam String cardRef,
                           @RequestParam String amount,
                           HttpSession session,
                           RedirectAttributes redirect) {
        if (!cardRef.equals(session.getAttribute(UNLOCKED_CARD))) {
            redirect.addFlashAttribute(SELECTED_CARD, cardRef);
            redirect.addFlashAttribute("error", "Enter the PIN first.");
            return "redirect:/atm";
        }
        try {
            // Plain digits only, so a form like 1E+2 is refused and not read as 100. The service then refuses a null amount,
            // after it has checked the card.
            BigDecimal value = amount.trim().matches("\\d+") ? new BigDecimal(amount.trim()) : null;
            AtmResult result = atmService.withdraw(cardRef, value);
            if (result.blocked()) {
                // A blocked card is ejected: the page starts again from "Select card".
                session.removeAttribute(UNLOCKED_CARD);
                redirect.addFlashAttribute("blockedMessage", result.message());
            } else if (result.approved()) {
                // The transaction is finished: show the new balance, eject the card and start from "Select card" again.
                session.removeAttribute(UNLOCKED_CARD);
                redirect.addFlashAttribute("result", result.message() + " Balance: "
                        + result.balanceAfter().toPlainString() + " BHD. Card ejected. Take your card.");
            } else {
                redirect.addFlashAttribute(SELECTED_CARD, cardRef);
                redirect.addFlashAttribute("error", result.message());
            }
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute(SELECTED_CARD, cardRef);
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/atm";
    }

    @PostMapping("/atm/eject")
    public String eject(@RequestParam String cardRef, HttpSession session, RedirectAttributes redirect) {
        session.removeAttribute(UNLOCKED_CARD);
        redirect.addFlashAttribute("result", "Card ejected. Take your card.");
        return "redirect:/atm";
    }
}
