package in.govjobs.portal.security;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.HttpMethod;
@Configuration
public class SecurityConfig {
 @Bean BCryptPasswordEncoder passwordEncoder(){return new BCryptPasswordEncoder();}
 @Bean UserDetailsService users(@Value("${govjobs.admin.username}") String user,@Value("${govjobs.admin.password}") String password) {
  if(password.length()<16 || password.startsWith("replace-with")) throw new IllegalStateException("Set a unique admin password of at least 16 characters");
  return new InMemoryUserDetailsManager(User.withUsername(user).password(new BCryptPasswordEncoder().encode(password)).roles("ADMIN").build());
 }
 @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
  return http.authorizeHttpRequests(a->a
    .requestMatchers(HttpMethod.GET,"/api/public/**","/api/auth/csrf").permitAll()
    .requestMatchers(HttpMethod.POST,"/api/admin/login").permitAll()
    .requestMatchers("/api/admin/**").hasRole("ADMIN").anyRequest().denyAll())
   .formLogin(f->f.loginProcessingUrl("/api/admin/login")
    .successHandler((req,res,auth)->res.setStatus(204))
    .failureHandler((req,res,ex)->res.sendError(401)))
   .logout(l->l.logoutUrl("/api/admin/logout").logoutSuccessHandler((req,res,auth)->res.setStatus(204)))
   .exceptionHandling(e->e.authenticationEntryPoint((req,res,ex)->res.sendError(401)))
   .requestCache(c->c.disable()).build();
 }
}
