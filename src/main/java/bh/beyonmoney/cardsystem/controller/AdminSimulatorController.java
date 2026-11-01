package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.BlockRuleService;
import bh.beyonmoney.cardsystem.service.PinCheckResult;
import bh.beyonmoney.cardsystem.service.SimulatorService;
import bh.beyonmoney.cardsystem.service.SimulatorState;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/**
 * Demo page of the System Admin: plays the role of the ATM and sends the result of each PIN attempt
 * to the same BlockRuleService that real events will use.
 */
@Controller
public class AdminSimulatorController {

    private final SimulatorService simulatorService;
    private final BlockRuleService blockRuleService;

    public AdminSimulatorController(SimulatorService simulatorService, BlockRuleService blockRuleService) {
        this.simulatorService = simulatorService;
        this.blockRuleService = blockRuleService;
    }

    @GetMapping("/admin/simulator")
    public String page(@RequestParam(required = false) String card, Model model) {
        List<SimulatorState.Option> options = simulatorService.options();
        String selected = card;
        if ((selected == null || selected.isBlank()) && !options.isEmpty()) {
            selected = options.get(0).cardRef();
        }
        model.addAttribute("options", options);
        model.addAttribute("selected", selected);
        if (selected != null) {
            try {
                model.addAttribute("state", simulatorService.state(selected));
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        model.addAttribute("activePage", "simulator");
        return "admin-simulator";
    }

    @PostMapping("/admin/simulator/pin")
    public String pin(@RequestParam String cardRef,
                      @RequestParam boolean correct,
                      RedirectAttributes redirect) {
        try {
            PinCheckResult result = blockRuleService.recordPinAttempt(cardRef, correct);
            redirect.addFlashAttribute(result.blocked() ? "blockedMessage" : "result", result.message());
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        redirect.addAttribute("card", cardRef);
        return "redirect:/admin/simulator";
    }

    @PostMapping("/admin/simulator/reset")
    public String reset(@RequestParam String cardRef, RedirectAttributes redirect) {
        try {
            blockRuleService.resetForDemo(cardRef);
            redirect.addFlashAttribute("result", "The card is active again and its PIN attempts were cleared.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        redirect.addAttribute("card", cardRef);
        return "redirect:/admin/simulator";
    }
}
