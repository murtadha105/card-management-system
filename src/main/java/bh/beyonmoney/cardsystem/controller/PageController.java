package bh.beyonmoney.cardsystem.controller;
import bh.beyonmoney.cardsystem.staff.AccessRequestType;
import bh.beyonmoney.cardsystem.service.AccessRequestService;

import bh.beyonmoney.cardsystem.service.LoginAttemptService;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.service.StaffManagmentService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import bh.beyonmoney.cardsystem.service.MailService;
import bh.beyonmoney.cardsystem.service.TokenService;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TokenType;
import org.springframework.beans.factory.annotation.Value;
@Controller
public class PageController {
    private final TokenService tokenService;
    private final MailService mailService;
    private final String baseUrl;
    private final AccessRequestService accessRequestService;
    private final StaffAccountRepository staffRepository;
    private final LoginAttemptService loginAttemptService;
    private final StaffManagmentService staffManagmentService;


    public PageController(StaffAccountRepository staffRepository,
                          LoginAttemptService loginAttemptService,
                          StaffManagmentService staffManagmentService,
                          TokenService tokenService,
                          MailService mailService,
                          @Value("${app.base-url}") String baseUrl,AccessRequestService accessRequestService) {
        this.staffRepository = staffRepository;
        this.loginAttemptService = loginAttemptService;
        this.staffManagmentService = staffManagmentService;
        this.tokenService = tokenService;
        this.mailService = mailService;
        this.baseUrl = baseUrl;
        this.accessRequestService = accessRequestService;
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
    @GetMapping("/admin/staff/new")
    public String newStaff(Model model)
    {
        model.addAttribute("roles", Role.values());
        return "staff-new";
    }

    @PostMapping("/admin/staff/{id}/unlock")
    public String unlock(@PathVariable Long id, RedirectAttributes redirect) {
        if (loginAttemptService.unlock(id)) {
            redirect.addFlashAttribute("success", "Account unlocked");
        } else {
            redirect.addFlashAttribute("error", "Only locked accounts can be unlocked");
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/staff/{id}/disable")
    public String disable(@PathVariable Long id, Authentication authentication, RedirectAttributes redirect)
    {
        try{
            staffManagmentService.disable(id,authentication.getName());

        }catch (IllegalArgumentException e)
        {
            redirect.addFlashAttribute("error", e.getMessage());

        }
        return "redirect:/admin";
    }
    @PostMapping("/admin/staff")
    public String createStaff(@RequestParam String fullName,
                              @RequestParam String email,
                              @RequestParam String phone,
                              @RequestParam Role role,
                              Authentication authentication,
                              RedirectAttributes redirect) {
        try {
            StaffAccount staff = staffManagmentService.create(fullName, email, phone, role);
            Long adminId = staffRepository.findByEmail(authentication.getName()).orElseThrow().getId();
            String token = tokenService.createToken(staff.getId(), TokenType.INVITE, adminId);
            String link = baseUrl + "/set-password?token=" + token;
            mailService.send(staff.getEmail(), "Your Card Management account",
                    "Hello " + staff.getFullName() + ",\n\nAn account was created for you.\n"
                            + "Set your password here (the link works once and expires in 24 hours):\n"
                            + link + "\n");
            redirect.addFlashAttribute("success", "Account created and the setup link was emailed");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/staff/new";
        }
        return "redirect:/admin";
    }




    @PostMapping("/admin/staff/{id}/enable")
    public String enable(@PathVariable Long id,RedirectAttributes redirect)
    {
        try {
            staffManagmentService.enable(id);
        }
        catch (IllegalArgumentException e)
        {
            redirect.addFlashAttribute("error",e.getMessage());
        }
        return "redirect:/admin";
    }
    @GetMapping("/set-password")
    public String setPasswordPage(@RequestParam String token, Model model) {
        try {
            tokenService.validate(token);
            model.addAttribute("token", token);
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
        }
        return "set-password";
    }
    @GetMapping("/forgot-password")
    public String forgotPage() {
        return "forgot-password";
    }

    @PostMapping("/set-password")
    public String setPassword(@RequestParam String token,
                              @RequestParam String password,
                              @RequestParam String confirm,
                              Model model,
                              RedirectAttributes redirect) {
        try {
            staffManagmentService.setPassword(token, password, confirm);
            redirect.addFlashAttribute("success", "Password set. You can sign in now.");
            return "redirect:/login";
        } catch (IllegalArgumentException e) {
            model.addAttribute("token", token);
            model.addAttribute("formError", e.getMessage());
            return "set-password";
        }
    }



    @PostMapping("/forgot-password")
    public String forgotSubmit(@RequestParam String email,
                               @RequestParam(required = false) String note,
                               RedirectAttributes redirect) {
        accessRequestService.submit(email, AccessRequestType.FORGOT_PASSWORD, note);
        redirect.addFlashAttribute("success",
                "If the account exists, your request has been sent to the System Admin.");
        return "redirect:/login";
    }
    @GetMapping("/account-locked")
    public String lockedPage() {
        return "account-locked";
    }

    @PostMapping("/account-locked")
    public String lockedSubmit(@RequestParam String email,
                               @RequestParam(required = false) String note,
                               RedirectAttributes redirect) {
        accessRequestService.submit(email, AccessRequestType.ACCOUNT_LOCKED, note);
        redirect.addFlashAttribute("success",
                "If the account exists, your unlock request has been sent to the System Admin.");
        return "redirect:/login";
    }



}
