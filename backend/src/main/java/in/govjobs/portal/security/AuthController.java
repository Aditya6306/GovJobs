package in.govjobs.portal.security;
import java.util.Map;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;
@RestController
public class AuthController {
 @GetMapping("/api/auth/csrf") public Map<String,String> csrf(CsrfToken token) {
  return Map.of("headerName",token.getHeaderName(),"token",token.getToken());
 }
 @GetMapping("/api/admin/me") public Map<String,String> me(Principal p){return Map.of("username",p.getName());}
}
