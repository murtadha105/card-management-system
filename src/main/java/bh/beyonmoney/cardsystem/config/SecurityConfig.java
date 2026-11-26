package bh.beyonmoney.cardsystem.config;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.service.AuditService;

@Configuration
public class SecurityConfig {
 @Bean  // / stores the returned object in Spring so other classes can use it
    public PasswordEncoder passwordEncoder(){
     return  new BCryptPasswordEncoder();  // tools for hashing
 }
 @Bean//httpSecurity comes from the spring it is fixed like board to write the rules
 public SecurityFilterChain securityFilterChain(HttpSecurity http, StaffAccountRepository staffRepository, AuditService auditService)throws Exception {
     http.authorizeHttpRequests(auth ->auth.requestMatchers("/login","/demo/login","/css/**","/js/**","/images/**","/set-password","/forgot-password","/account-locked","/chat/**","/atm","/atm/**","/shop","/shop/**","/request-status","/request-status/**","/error").permitAll()
             .requestMatchers("/agent","/agent/**").hasRole("SUPPORT_AGENT")
             .requestMatchers("/cards", "/cards/**").hasRole("CARDS_TEAM")
             .requestMatchers("/fraud", "/fraud/**").hasRole("FRAUD_MANAGER")
             .requestMatchers("/operations", "/operations/**").hasRole("OPERATIONS_MANAGER")
             .requestMatchers("/admin","/admin/**").hasRole("SYSTEM_ADMIN")

             .anyRequest().authenticated());   //rest pages need to login  we don't mention it!



     http.formLogin(form -> form.loginPage("/login")   //login page for us instead of the  spring default page
             .defaultSuccessUrl("/home", true)
             .failureHandler((request, response, exception) -> {
                 String target = "/login?error";
                 if (exception instanceof LockedException) {
                     target = "/account-locked";
                     //
                 } else if (exception instanceof DisabledException) {
                     String email = request.getParameter("username");
                     String reason = staffRepository.findByEmail(email)
                             .map(s -> s.getStatus() == AccountStatus.PENDING ? "pending" : "disabled")
                             .orElse("disabled");
                     target = "/login?" + reason;
                 } else if (staffRepository.findByEmail(request.getParameter("username"))
                         .map(s -> s.getStatus() == AccountStatus.LOCKED).orElse(false)) {
                     // The wrong password that reached the limit has just locked the account (the failure event runs
                     // before this handler), so the user is told now and not only on the next try.
                     target = "/account-locked";
                 }
                 response.sendRedirect(target);
             })
             .permitAll());

     // A sign-in page that was opened before a restart, or left open until the session ended, sends a token that is no
     // longer valid. That is not a missing permission, so the person goes back to a fresh sign-in page instead of the
     // "No access" page. Every other refusal keeps the normal 403 page.
     http.exceptionHandling(handling -> handling.accessDeniedHandler((request, response, denied) -> {
         String path = request.getRequestURI();
         if (denied instanceof CsrfException && (path.endsWith("/login") || path.endsWith("/demo/login"))) {
             response.sendRedirect(request.getContextPath() + "/login?expired");
             return;
         }
         new AccessDeniedHandlerImpl().handle(request, response, denied);
     }));

     // A signed-in person whose account was disabled or locked is signed out on the next request.
     http.addFilterAfter(new ActiveAccountFilter(staffRepository), UsernamePasswordAuthenticationFilter.class);

     http.logout(logout -> logout
             .addLogoutHandler((request, response, authentication) -> {
                 if (authentication != null) {
                     auditService.logCurrentUser(AuditAction.LOGOUT, "Signed out");
                 }
             })
             .logoutSuccessUrl("/login?logout"));

     return http.build();
 }

}
