package in.govjobs.portal.notices;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Repository
public class NoticeStore {
 private final JdbcTemplate db; private final ObjectMapper json;
 public NoticeStore(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
 private JsonNode parse(String s){try{return json.readTree(s);}catch(Exception e){throw new IllegalStateException(e);}}
 private final RowMapper<Notice> mapper=(r,i)->new Notice(r.getObject("id",UUID.class),r.getString("source_name"),r.getString("source_url"),r.getString("title"),r.getString("kind"),parse(r.getString("details")),r.getTimestamp("created_at").toInstant(),r.getTimestamp("published_at")==null?null:r.getTimestamp("published_at").toInstant());
 public List<Notice> published(String kind,String q,int page,int size){
  return db.query("SELECT * FROM notices WHERE status='PUBLISHED' AND (?='' OR kind=?) AND (? <> 'JOB' OR kind <> 'JOB' OR jsonb_extract_path_text(details,'deadlineIso') IS NULL OR jsonb_extract_path_text(details,'deadlineIso') >= to_char((now() AT TIME ZONE 'Asia/Kolkata')::date,'YYYY-MM-DD')) AND (?='' OR strpos(lower(title || ' ' || source_name || ' ' || details::text),lower(?))>0) ORDER BY published_at DESC,id LIMIT ? OFFSET ?",mapper,kind,kind,kind,q,q,size+1,page*size);
 }
 public Notice detail(UUID id){return db.query("SELECT * FROM notices WHERE id=? AND status='PUBLISHED'",mapper,id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
 public List<Map<String,Object>> pending(){return db.query("SELECT * FROM notices WHERE status='PENDING' ORDER BY created_at DESC LIMIT 200",(r,i)->Map.of("notice",mapper.mapRow(r,i),"evidence",r.getString("evidence")));}
 public boolean seen(String url,String hash){return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM notices WHERE source_url=? AND content_hash=?)",Boolean.class,url,hash));}
 public boolean draft(String name,String url,String hash,String title,String kind,JsonNode details,String evidence){
  return db.update("INSERT INTO notices(id,source_name,source_url,content_hash,title,kind,details,evidence) VALUES(?,?,?,?,?,?,?::jsonb,?) ON CONFLICT(source_url,content_hash) DO NOTHING",UUID.randomUUID(),name,url,hash,title,kind,details.toString(),evidence)>0;
 }
 @Transactional public void review(UUID id,boolean approve,String reviewer){
  var rows=db.query("SELECT * FROM notices WHERE id=? AND status='PENDING' FOR UPDATE",mapper,id);
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Notice already reviewed or missing");
  var n=rows.getFirst();
  if(approve){
   db.query("SELECT pg_advisory_xact_lock(hashtext(?))",r->{},n.sourceUrl());
   if(Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM notices WHERE source_url=? AND status='PUBLISHED' AND created_at>?)",Boolean.class,n.sourceUrl(),java.sql.Timestamp.from(n.createdAt()))))throw new ResponseStatusException(HttpStatus.CONFLICT,"A newer revision is already published");
   db.update("UPDATE notices SET status='SUPERSEDED' WHERE source_url=? AND status='PUBLISHED'",n.sourceUrl());
  }
  db.update("UPDATE notices SET status=?,reviewed_at=now(),reviewed_by=?,published_at=CASE WHEN ? THEN now() ELSE NULL END WHERE id=?",approve?"PUBLISHED":"REJECTED",reviewer,approve,id);
 }
 public void log(String source,String message){db.update("INSERT INTO scan_logs(source_name,message) VALUES(?,?)",source,message);}
 public List<Map<String,Object>> logs(){return db.queryForList("SELECT source_name,message,created_at FROM scan_logs ORDER BY id DESC LIMIT 100");}
 public Map<String,Object> counts(){return db.queryForMap("SELECT count(*) FILTER(WHERE status='PENDING') AS pending,count(*) FILTER(WHERE status='PUBLISHED') AS published,count(*) FILTER(WHERE status='REJECTED') AS rejected FROM notices");}
}
