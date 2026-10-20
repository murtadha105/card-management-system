package bh.beyonmoney.cardsystem.config;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
 @Bean  // / stores the returned object in Spring so other classes can use it
    public PasswordEncoder passwordEncoder(){
     return  new BCryptPasswordEncoder();  // tools for hashing
 }
 @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)throws Exception
 {
     http.authorizeHttpRequests(auth ->auth.requestMatchers("/login","/css/**","/images/**").permitAll()
             .requestMatchers("/agent").hasRole("SUPPORT_AGENT")
             .requestMatchers("/cards").hasRole("CARDS_TEAM")
             .requestMatchers("/fraud").hasRole("FRAUD_MANAGER")
             .requestMatchers("/operations").hasRole("OPERATIONS_MANAGER")
             .requestMatchers("/admin","/admin/**").hasRole("SYSTEM_ADMIN")

             .anyRequest().authenticated());



     http.formLogin(form -> form.loginPage("/login")
             .defaultSuccessUrl("/home", true)
             .failureHandler((request, response, exception) -> {
                 String reason = "error";
                 if (exception instanceof LockedException) {
                     reason = "locked";
                 } else if (exception instanceof DisabledException) {
                     reason = "disabled";
                 }
                 response.sendRedirect("/login?" + reason);
             })
             .permitAll());
     http.logout(logout ->logout.logoutSuccessUrl("/login?logout"));


     return http.build();
 }

}
