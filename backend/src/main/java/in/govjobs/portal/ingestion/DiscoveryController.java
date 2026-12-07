package in.govjobs.portal.ingestion;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.util.Map;
@RestController
@RequestMapping("/api/admin/discovery")
public class DiscoveryController {
 private final DiscoveryService discovery;
 public DiscoveryController(DiscoveryService discovery){this.discovery=discovery;}
 @GetMapping public Map<String,Object> status(){return discovery.status();}
 @PostMapping("/scan") @ResponseStatus(HttpStatus.ACCEPTED) public void scan(){
  var status=discovery.status();
  if(!Boolean.TRUE.equals(status.get("enabled"))||!Boolean.TRUE.equals(status.get("aiConfigured")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Enable crawling and configure AI first");
  if(Boolean.TRUE.equals(status.get("running")))throw new ResponseStatusException(HttpStatus.CONFLICT,"Scan already running");
  if(!discovery.requestScan())throw new ResponseStatusException(HttpStatus.CONFLICT,"Scan already running");
 }
}
