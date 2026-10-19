package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.staff.StaffAccountRepository;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    private final StaffAccountRepository staffRepository;

    public PageController(StaffAccountRepository staffRepository) {
        this.staffRepository = staffRepository;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/home")
    public String home(Authentication authentication) {
        for (GrantedAuthority a : authentication.getAuthorities()) {
            switch (a.getAuthority()) {
                case "ROLE_CARDS_TEAM":
                    return "redirect:/cards";
                case "ROLE_FRAUD_MANAGER":
                    return "redirect:/fraud";
                case "ROLE_SUPPORT_AGENT":
                    return "redirect:/agent";
                case "ROLE_OPERATIONS_MANAGER":
                    return "redirect:/operations";
                case "ROLE_SYSTEM_ADMIN":
                    return "redirect:/admin";
            }
        }
        return "home";
    }

    @GetMapping("/agent")
    public String agent() {
        return "agent";
    }

    @GetMapping("/cards")
    public String cards() {
        return "cards";
    }

    @GetMapping("/fraud")
    public String fraud() {
        return "fraud";
    }

    @GetMapping("/operations")
    public String operations() {
        return "operations";
    }

    @GetMapping("/admin")
    public String admin(Model model) {
        model.addAttribute("staff", staffRepository.findAll());
        return "admin";
    }
}
