package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.DemoLoginService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

/** The demo quick login of the sign-in page. It is loaded only when app.demo.quick-login is true. */
@Controller
@ControllerAdvice(assignableTypes = PageController.class)
@ConditionalOnProperty(name = "app.demo.quick-login", havingValue = "true")
public class DemoLoginController {

    private final DemoLoginService service;
    private final SecurityContextRepository contexts = new HttpSessionSecurityContextRepository();

    public DemoLoginController(DemoLoginService service) {
        this.service = service;
    }

    /** The buttons for the sign-in page. */
    @ModelAttribute("demoUsers")
    public List<DemoLoginService.Entry> demoUsers() {
        return service.entries();
    }

    @PostMapping("/demo/login")
    public String login(@RequestParam UUID id, HttpServletRequest request, HttpServletResponse response,
                        RedirectAttributes redirect) {
        try {
            UserDetails user = service.loginAs(id, request.getRemoteAddr());
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
            SecurityContextHolder.setContext(context);
            contexts.saveContext(context, request, response);
            return "redirect:/home";
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/login?error";
        }
    }
}
