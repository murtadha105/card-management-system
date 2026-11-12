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
    public String saveRule(@PathVariable String code,
                           @RequestParam(defaultValue = "false") String active,
                           @RequestParam(required = false) String attemptLimit,
                           @RequestParam(required = false) String windowMinutes,
                           Authentication authentication,
                           RedirectAttributes redirect) {
        try {
            // A wrong value shows a clear message on the page instead of an error page.
            RuleCode rule = ruleOf(code);
            settingsService.updateRule(rule, "true".equals(active),
                    wholeNumber(attemptLimit, "Attempt limit"), wholeNumber(windowMinutes, "Time window"),
                    authentication.getName());
            redirect.addFlashAttribute("success", "Rule " + rule + " updated");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/settings";
    }

    private static RuleCode ruleOf(String code) {
        try {
            return RuleCode.valueOf(code);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown rule");
        }
    }

    /** A whole number from the form, or a message that says which field is wrong. */
    private static int wholeNumber(String text, String field) {
        try {
            return Integer.parseInt(text == null ? "" : text.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(field + " must be a whole number, for example 3");
        }
    }

    @PostMapping("/admin/settings/app/{key}")
    public String saveSetting(@PathVariable String key,
                              @RequestParam(required = false) String value,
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