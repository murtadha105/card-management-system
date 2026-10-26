package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.CustomerService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class AgentController {

    private final CustomerService customerService;

    public AgentController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/agent")
    public String searchPage() {
        return "agent";
    }

    @PostMapping("/agent/search")
    public String search(@RequestParam String cpr,
                         @RequestParam String mobile,
                         RedirectAttributes redirect) {
        try {
            return customerService.findRef(cpr, mobile)
                    .map(ref -> "redirect:/agent/customers/" + ref)
                    .orElseGet(() -> {
                        redirect.addFlashAttribute("error", "No customer found");
                        return "redirect:/agent";
                    });
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/agent";
        }
    }

    @GetMapping("/agent/customers/{ref}")
    public String customer(@PathVariable String ref, Model model) {
        model.addAttribute("customer", customerService.view(ref)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)));
        return "customer-view";
    }
}