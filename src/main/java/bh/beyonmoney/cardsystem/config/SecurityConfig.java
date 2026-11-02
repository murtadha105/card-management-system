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
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.staff.AuditAction;

@Configuration
public class SecurityConfig {
 @Bean  // / stores the returned object in Spring so other classes can use it
    public PasswordEncoder passwordEncoder(){
     return  new BCryptPasswordEncoder();  // tools for hashing
 }
 @Bean//httpSecurity comes from the spring it is fixed like board to write the rules
 public SecurityFilterChain securityFilterChain(HttpSecurity http, StaffAccountRepository staffRepository, AuditService auditService)throws Exception {
     http.authorizeHttpRequests(auth ->auth.requestMatchers("/login","/css/**","/js/**","/images/**","/set-password","/forgot-password","/account-locked","/chat/**","/atm","/atm/**","/shop","/shop/**").permitAll()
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
                 }
                 response.sendRedirect(target);
             })
             .permitAll());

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
