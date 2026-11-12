package bh.beyonmoney.cardsystem.config;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Ends the session of a staff member whose account is no longer ACTIVE.
 *
 * The status is checked at sign-in only, so without this filter an admin who disables (or an account that gets
 * locked) would not stop a person who is already signed in: the session would keep working until it times out.
 * On every request of a signed-in user this filter reads the current status; if it is not ACTIVE, the session is
 * invalidated and the user goes back to the sign-in page. Customers (chat, ATM and shop pages) are not signed in
 * as staff, so they are not affected.
 */
public class ActiveAccountFilter extends OncePerRequestFilter {

    private final StaffAccountRepository staffRepository;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

    public ActiveAccountFilter(StaffAccountRepository staffRepository) {
        this.staffRepository = staffRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/images/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken)) {
            AccountStatus status = staffRepository.findByEmail(authentication.getName())
                    .map(staff -> staff.getStatus())
                    .orElse(null);
            if (status != AccountStatus.ACTIVE) {
                logoutHandler.logout(request, response, authentication);
                response.sendRedirect(request.getContextPath()
                        + (status == AccountStatus.LOCKED ? "/account-locked" : "/login?disabled"));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
