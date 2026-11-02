package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AtmService;
import bh.beyonmoney.cardsystem.service.PurchaseResult;
import bh.beyonmoney.cardsystem.service.ShopService;
import bh.beyonmoney.cardsystem.service.SimulatorState;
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
 * The public demo merchant. Like the ATM page it exists only when app.simulator.enabled is true.
 * It plays the payment processor: the button chosen decides what happens to the payment.
 */
@Controller
@ConditionalOnProperty(name = "app.simulator.enabled", havingValue = "true")
public class ShopController {

    private final ShopService shopService;
    private final AtmService atmService;

    public ShopController(ShopService shopService, AtmService atmService) {
        this.shopService = shopService;
        this.atmService = atmService;
    }

    @GetMapping("/shop")
    public String page(@RequestParam(required = false) String card, Model model) {
        List<SimulatorState.Option> cards = atmService.cards();
        String selected = card;
        if ((selected == null || selected.isBlank()) && !cards.isEmpty()) {
            selected = cards.get(0).cardRef();
        }
        model.addAttribute("cards", cards);
        model.addAttribute("selected", selected);
        model.addAttribute("holdMinutes", shopService.holdMinutes());
        if (selected != null) {
            model.addAttribute("held", shopService.heldFor(selected));
        }
        return "shop";
    }

    @PostMapping("/shop/pay")
    public String pay(@RequestParam String cardRef,
                      @RequestParam String amount,
                      @RequestParam ShopService.Mode mode,
                      RedirectAttributes redirect) {
        redirect.addAttribute("card", cardRef);
        try {
            PurchaseResult result = shopService.pay(cardRef, new BigDecimal(amount.trim()), mode);
            redirect.addFlashAttribute(result.approved() ? "result" : "error", result.message());
        } catch (NumberFormatException e) {
            redirect.addFlashAttribute("error", "Enter a valid amount.");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/shop";
    }
}
