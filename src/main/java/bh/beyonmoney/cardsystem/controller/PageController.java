package bh.beyonmoney.cardsystem.controller;

import java.util.UUID;
import bh.beyonmoney.cardsystem.staff.*;
import bh.beyonmoney.cardsystem.service.AccessRequestService;
import bh.beyonmoney.cardsystem.service.AuditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import bh.beyonmoney.cardsystem.service.LoginAttemptService;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.service.StaffManagementService;
import org.springframework.mail.MailException;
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
import bh.beyonmoney.cardsystem.service.PasswordResetService;
import bh.beyonmoney.cardsystem.service.RequestCooldown;
import bh.beyonmoney.cardsystem.service.TokenService;
import org.springframework.beans.factory.annotation.Value;
@Controller
public class PageController {

    private final RequestCooldown requestCooldown;
    private final TokenService tokenService;
    private final MailService mailService;
    private final String baseUrl;
    private final AccessRequestService accessRequestService;
    private final StaffAccountRepository staffRepository;
    private final LoginAttemptService loginAttemptService;
    private final StaffManagementService staffManagementService;
    private final AuditService auditService;
    private final PasswordResetService passwordResetService;
    private static final Logger log = LoggerFactory.getLogger(PageController.class);

    public PageController(StaffAccountRepository staffRepository,
                          LoginAttemptService loginAttemptService,
                          StaffManagementService staffManagementService,
                          TokenService tokenService,
                          MailService mailService,
                          @Value("${app.base-url}") String baseUrl,
                          AccessRequestService accessRequestService,
                          AuditService auditService,
                          PasswordResetService passwordResetService,
                          RequestCooldown requestCooldown) {
        this.requestCooldown = requestCooldown;
        this.auditService = auditService;
        this.passwordResetService = passwordResetService;
        this.staffRepository = staffRepository;
        this.loginAttemptService = loginAttemptService;
        this.staffManagementService = staffManagementService;
        this.tokenService = tokenService;
        this.mailService = mailService;
        this.baseUrl = baseUrl;
        this.accessRequestService = accessRequestService;
    }

    @Value("${app.simulator.enabled:false}")
    private boolean simulatorEnabled;

    @GetMapping("/login")
    public String login(Model model) {
        model.addAttribute("simulatorEnabled", simulatorEnabled);
        return "login";
    }

    /** The site address on its own: signed-in staff go to their home page, everyone else to the sign-in page. */
    @GetMapping("/")
    public String root() {
        return "redirect:/home";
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
                    return "redirect:/agent/chats";
                case "ROLE_OPERATIONS_MANAGER":
                    return "redirect:/operations";
                case "ROLE_SYSTEM_ADMIN":
                    return "redirect:/admin";
            }
        }
        return "home";
    }

    

    @GetMapping("/admin")
    public String admin(Model model) {
        model.addAttribute("staff", staffRepository.findAll());
        model.addAttribute("activePage", "staff");
        return "admin";
    }
    @GetMapping("/admin/staff/new")
    public String newStaff(Model model)
    {
        model.addAttribute("roles", Role.values());
        model.addAttribute("activePage","staff");
        return "staff-new";
    }

    @PostMapping("/admin/staff/{id}")
    public String updateStaff(@PathVariable UUID id,
                              @RequestParam String fullName,
                              @RequestParam String phone,
                              RedirectAttributes redirect) {
        try {
            staffManagementService.update(id, fullName, phone);
            redirect.addFlashAttribute("success", "Details updated");
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/staff/{id}/unlock")
    public String unlock(@PathVariable UUID id, RedirectAttributes redirect) {
        if (loginAttemptService.unlock(id)) {
            redirect.addFlashAttribute("success", "Account unlocked");
        } else {
            redirect.addFlashAttribute("error", "Only locked accounts can be unlocked");
        }
        return "redirect:/admin";
    }

    @PostMapping("/admin/staff/{id}/disable")
    public String disable(@PathVariable UUID id, Authentication authentication, RedirectAttributes redirect)
    {
        try{
            staffManagementService.disable(id,authentication.getName());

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
            StaffAccount staff = staffManagementService.create(fullName, email, phone, role);
            UUID adminId = staffRepository.findByEmail(authentication.getName()).orElseThrow().getId();
            if (sendInvite(staff, adminId)) {
                redirect.addFlashAttribute("success", "Account created and the setup link was emailed");
            } else {
                redirect.addFlashAttribute("error",
                        "Account created, but the email could not be sent. Use Resend invite.");
            }
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/staff/new";
        }
        return "redirect:/admin";
    }
        private boolean sendInvite(StaffAccount staff, UUID adminId)
        {
         String token = tokenService.createToken(staff.getId(),TokenType.INVITE,adminId);
         String link = baseUrl + "/set-password?token="+token;
    try {
        mailService.send(staff.getEmail(), "Your Card Management account",
                "Hello " + staff.getFullName() + ",\n\nAn account was created for you.\n"
                        + "Set your password here (the link works once and expires in "
                        + tokenService.inviteValidityHours() + " hours):\n"
                        + link + "\n");
        auditService.logCurrentUser(AuditAction.INVITE_SENT, "Invite sent to " + staff.getEmail());
        return true;
    } catch (MailException e) {
        log.warn("Invite email to {} failed: {}", staff.getEmail(), e.getMessage());
        return false;
    }

}



    @PostMapping("/admin/staff/{id}/enable")
    public String enable(@PathVariable UUID id,RedirectAttributes redirect)
    {
        try {
            staffManagementService.enable(id);
        }
        catch (IllegalArgumentException e)
        {
            redirect.addFlashAttribute("error",e.getMessage());
        }
        return "redirect:/admin";
    }
    @PostMapping("/admin/staff/{id}/resend-invite")
    public String resendInvite(@PathVariable UUID id,
                               Authentication authentication,
                               RedirectAttributes redirect) {
        StaffAccount staff = staffRepository.findById(id).orElse(null);
        if (staff == null || staff.getStatus() != AccountStatus.PENDING) {
            redirect.addFlashAttribute("error", "Only pending accounts can be sent an invite");
            return "redirect:/admin";
        }
        UUID adminId = staffRepository.findByEmail(authentication.getName()).orElseThrow().getId();
        if (sendInvite(staff, adminId)) {
            redirect.addFlashAttribute("success", "Invite sent again");
        } else {
            redirect.addFlashAttribute("error", "The email could not be sent. Check the mail settings and try again.");
        }
        return "redirect:/admin";
    }    @GetMapping("/set-password")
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
            staffManagementService.setPassword(token, password, confirm);
            redirect.addFlashAttribute("success", "Password set. You can sign in now.");
            return "redirect:/login";
        } catch (IllegalArgumentException e) {
            model.addAttribute("token", token);
            model.addAttribute("formError", e.getMessage());
            return "set-password";

        }
    }



    @PostMapping("/forgot-password")
    public String forgotSubmit(@RequestParam String email, RedirectAttributes redirect) {
        // The same wait for every email, known or not, so this answer never shows which emails have an account.
        if (!requestCooldown.tryAcquire("reset", email)) {
            redirect.addFlashAttribute("error",
                    "The reset email was just sent. Please wait 2 minutes if it has not arrived.");
            return "redirect:/forgot-password";
        }
        passwordResetService.request(email);
        redirect.addFlashAttribute("success",
                "If this email belongs to an active account, a reset link has been sent to it. "
                        + "If it does not arrive, wait 2 minutes before trying again.");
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
        if (!requestCooldown.tryAcquire("unlock", email)) {
            redirect.addFlashAttribute("error",
                    "Your unlock request was just sent. Please wait 2 minutes before sending another one.");
            return "redirect:/account-locked";
        }
        accessRequestService.submit(email, AccessRequestType.ACCOUNT_LOCKED, note);
        redirect.addFlashAttribute("success",
                "If the account exists, your unlock request has been sent to the System Admin.");
        return "redirect:/login";
    }



}
