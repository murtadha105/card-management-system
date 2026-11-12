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

    private static final String SELECTED_CARD = "selectedCard";

    private final ShopService shopService;
    private final AtmService atmService;

    public ShopController(ShopService shopService, AtmService atmService) {
        this.shopService = shopService;
        this.atmService = atmService;
    }

    @GetMapping("/shop")
    public String page(Model model) {
        List<SimulatorState.Option> cards = atmService.cards();
        // The card travels as a flash attribute, so it lasts for one page load and a refresh starts again.
        String selected = (String) model.getAttribute(SELECTED_CARD);
        model.addAttribute("cards", cards);
        model.addAttribute("selected", selected);
        model.addAttribute("holdMinutes", shopService.holdMinutes());
        return "shop";
    }

    @PostMapping("/shop/select")
    public String select(@RequestParam String cardRef, RedirectAttributes redirect) {
        redirect.addFlashAttribute(SELECTED_CARD, cardRef);
        return "redirect:/shop";
    }

    @PostMapping("/shop/pay")
    public String pay(@RequestParam String cardRef,
                      @RequestParam String amount,
                      @RequestParam ShopService.Mode mode,
                      RedirectAttributes redirect) {
        redirect.addFlashAttribute(SELECTED_CARD, cardRef);
        try {
            // Plain numbers only, so a form like 1E+2 is refused and not read as 100.
            if (!amount.trim().matches("\\d+(\\.\\d+)?")) {
                throw new NumberFormatException();
            }
            PurchaseResult result = shopService.pay(cardRef, new BigDecimal(amount.trim()), mode);
            redirect.addFlashAttribute(result.approved() ? "result" : "error", result.message());
        } catch (NumberFormatException e) {
            redirect.addFlashAttribute("error", ShopService.INVALID_AMOUNT);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/shop";
    }

    @PostMapping("/shop/topup")
    public String topUp(@RequestParam String cardRef,
                        @RequestParam String amount,
                        RedirectAttributes redirect) {
        redirect.addFlashAttribute(SELECTED_CARD, cardRef);
        try {
            if (!amount.trim().matches("\\d+(\\.\\d+)?")) {
                throw new NumberFormatException();
            }
            PurchaseResult result = shopService.topUp(cardRef, new BigDecimal(amount.trim()));
            redirect.addFlashAttribute("result", result.message());
        } catch (NumberFormatException e) {
            redirect.addFlashAttribute("error", ShopService.INVALID_TOP_UP);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/shop";
    }
}
