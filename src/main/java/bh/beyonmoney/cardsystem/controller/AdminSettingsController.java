package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.SettingsService;
import bh.beyonmoney.cardsystem.staff.RuleCode;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

@Controller
public class AdminSettingsController {

    private final SettingsService settingsService;

    public AdminSettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping("/admin/settings")
    public String page(Model model) {
        model.addAttribute("rules", settingsService.rules());
        model.addAttribute("settings", settingsService.settings());
        model.addAttribute("activePage", "settings");
        return "admin-settings";
    }

    @PostMapping("/admin/settings/rules/{code}")
    public String saveRule(@PathVariable RuleCode code,
                           @RequestParam(defaultValue = "false") boolean active,
                           @RequestParam int attemptLimit,
                           @RequestParam int windowMinutes,
                           @RequestParam(required = false) BigDecimal amountPercent,
                           Authentication authentication,
                           RedirectAttributes redirect) {
        try {
            settingsService.updateRule(code, active, attemptLimit, windowMinutes,
                    amountPercent, authentication.getName());
            redirect.addFlashAttribute("success", "Rule " + code + " updated");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/settings";
    }

    @PostMapping("/admin/settings/app/{key}")
    public String saveSetting(@PathVariable String key,
                              @RequestParam String value,
                              Authentication authentication,
                              RedirectAttributes redirect) {
        try {
            settingsService.updateSetting(key, value, authentication.getName());
            redirect.addFlashAttribute("success", "Setting " + key + " updated");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/settings";
    }
}