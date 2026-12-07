package in.govjobs.portal.notices;
import java.util.*;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
@RestController
public class NoticeController {
 private final NoticeStore store;
 public NoticeController(NoticeStore store){this.store=store;}
 @GetMapping("/api/public/notices") public Map<String,Object> list(@RequestParam(defaultValue="") String kind,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="30") int size){
  if(!Set.of("","JOB","ADMIT_CARD","RESULT","ANSWER_KEY").contains(kind)||q.length()>200||page<0||page>10000||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  var rows=store.published(kind,q,page,size);
  return Map.of("items",rows.subList(0,Math.min(size,rows.size())),"hasMore",rows.size()>size);
 }
 @GetMapping("/api/public/notices/{id}") public Notice detail(@PathVariable UUID id){return store.detail(id);}
 @GetMapping("/api/admin/notices") public Object pending(){return store.pending();}
 @GetMapping("/api/admin/counts") public Object counts(){return store.counts();}
 @GetMapping("/api/admin/logs") public Object logs(){return store.logs();}
 @PostMapping("/api/admin/notices/{id}/approve") @ResponseStatus(HttpStatus.NO_CONTENT) public void approve(@PathVariable UUID id,Principal p){store.review(id,true,p.getName());}
 @PostMapping("/api/admin/notices/{id}/reject") @ResponseStatus(HttpStatus.NO_CONTENT) public void reject(@PathVariable UUID id,Principal p){store.review(id,false,p.getName());}
}
