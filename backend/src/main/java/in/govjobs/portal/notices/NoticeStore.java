package in.govjobs.portal.notices;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Repository
public class NoticeStore {
 private final JdbcTemplate db; private final ObjectMapper json;
 public NoticeStore(JdbcTemplate db,ObjectMapper json){this.db=db;this.json=json;}
 private JsonNode parse(String s){try{return json.readTree(s);}catch(Exception e){throw new IllegalStateException(e);}}
 private static String sourceKey(String url){
  try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8)));}
  catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
 }
 private final RowMapper<Notice> mapper=(r,i)->new Notice(UUID.fromString(r.getString("id")),r.getString("source_name"),r.getString("source_url"),r.getString("title"),r.getString("kind"),parse(r.getString("details")),r.getTimestamp("created_at").toInstant(),r.getTimestamp("published_at")==null?null:r.getTimestamp("published_at").toInstant());
 public List<Notice> published(String kind,String q,int page,int size){
  String today=LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
  return db.query("""
    SELECT * FROM notices WHERE status='PUBLISHED' AND (?='' OR kind=?)
    AND (? <> 'JOB' OR kind <> 'JOB' OR JSON_EXTRACT(details,'$.deadlineIso') IS NULL
         OR JSON_UNQUOTE(JSON_EXTRACT(details,'$.deadlineIso')) >= ?)
    AND (?='' OR LOCATE(LOWER(?),LOWER(CONCAT(title,' ',source_name,' ',CAST(details AS CHAR))))>0)
    ORDER BY published_at DESC,id LIMIT ? OFFSET ?
    """,mapper,kind,kind,kind,today,q,q,size+1,page*size);
 }
 public Notice detail(UUID id){return db.query("SELECT * FROM notices WHERE id=? AND status='PUBLISHED'",mapper,id.toString()).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));}
 public List<Map<String,Object>> pending(){return db.query("SELECT * FROM notices WHERE status='PENDING' ORDER BY created_at DESC,id LIMIT 200",(r,i)->Map.of("notice",mapper.mapRow(r,i),"evidence",r.getString("evidence")));}
 public List<Map<String,Object>> applicationJobsNeedingEnrichment(){
  return db.query("""
    SELECT n.* FROM notices n
    WHERE n.status IN ('PENDING','PUBLISHED') AND n.kind='JOB'
      AND n.source_url LIKE 'https://ibpsreg.ibps.in/%'
      AND JSON_EXTRACT(n.details,'$.officialNotificationUrl') IS NULL
      AND NOT EXISTS (
       SELECT 1 FROM notices newer WHERE newer.source_key=n.source_key
        AND newer.status IN ('PENDING','PUBLISHED') AND newer.id<>n.id
        AND (newer.created_at>n.created_at OR (newer.created_at=n.created_at AND newer.id>n.id))
      )
    ORDER BY n.created_at DESC,n.id DESC LIMIT 12
    """,(r,i)->Map.of("notice",mapper.mapRow(r,i),"evidence",r.getString("evidence")));
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public boolean createEnrichmentRevision(UUID id,String hash,JsonNode details,String evidence){
  var keys=db.query("SELECT source_key FROM notices WHERE id=?",(r,i)->r.getString(1),id.toString());
  if(keys.isEmpty())return false;
  String key=keys.getFirst();
  db.queryForObject("SELECT source_key FROM notice_sources WHERE source_key=? FOR UPDATE",String.class,key);
  var rows=db.query("SELECT * FROM notices WHERE id=? AND status IN ('PENDING','PUBLISHED') AND JSON_EXTRACT(details,'$.officialNotificationUrl') IS NULL FOR UPDATE",mapper,id.toString());
  if(rows.isEmpty())return false;
  var n=rows.getFirst();
  var created=java.sql.Timestamp.from(n.createdAt());
  if(Boolean.TRUE.equals(db.queryForObject("""
    SELECT EXISTS(SELECT 1 FROM notices WHERE source_key=? AND status IN ('PENDING','PUBLISHED')
      AND id<>? AND (created_at>? OR (created_at=? AND id>?)))
    """,Boolean.class,key,id.toString(),created,created,id.toString())))return false;
  if(seen(n.sourceUrl(),hash))return false;
  var revision=details.deepCopy();
  if(!(revision instanceof com.fasterxml.jackson.databind.node.ObjectNode obj))throw new IllegalArgumentException("Expected object details");
  obj.put("revisionOf",id.toString());
  if(n.publishedAt()!=null)obj.put("publishedRevision",true);
  db.update("INSERT INTO notices(id,source_key,source_name,source_url,content_hash,title,kind,details,evidence) VALUES(?,?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),key,n.sourceName(),n.sourceUrl(),hash,n.title(),n.kind(),obj.toString(),evidence);
  db.update("UPDATE notices SET status='SUPERSEDED' WHERE id=? AND status='PENDING'",id.toString());
  return true;
 }
 /** Reuse extraction only for the exact official URL and identical document bytes.
  * Rejected and superseded documents are intentionally excluded. */
 public Optional<Map<String,Object>> extractedDocument(String url,String contentHash){
  return db.query("SELECT * FROM notices WHERE source_key=? AND content_hash=? AND kind='JOB' AND status IN ('PENDING','PUBLISHED')", (r,i)->Map.<String,Object>of("notice",mapper.mapRow(r,i),"evidence",r.getString("evidence")),sourceKey(url),contentHash).stream().findFirst();
 }
 public boolean seen(String url,String hash){return Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM notices WHERE source_key=? AND content_hash=?)",Boolean.class,sourceKey(url),hash));}
 @Transactional public boolean draft(String name,String url,String hash,String title,String kind,JsonNode details,String evidence){
  String key=sourceKey(url);
  db.update("INSERT INTO notice_sources(source_key,source_url) VALUES(?,?) ON DUPLICATE KEY UPDATE source_key=notice_sources.source_key",key,url);
  try{
   return db.update("INSERT INTO notices(id,source_key,source_name,source_url,content_hash,title,kind,details,evidence) VALUES(?,?,?,?,?,?,?,?,?)",UUID.randomUUID().toString(),key,name,url,hash,title,kind,details.toString(),evidence)>0;
  }catch(DuplicateKeyException ex){
   if(seen(url,hash))return false;
   throw ex;
  }
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public void review(UUID id,boolean approve,String reviewer){
  String noticeId=id.toString();
  var keys=db.query("SELECT source_key FROM notices WHERE id=?",(r,i)->r.getString(1),noticeId);
  if(keys.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Notice already reviewed or missing");
  String key=keys.getFirst();
  // Serialize all revisions of one source with a transaction-scoped InnoDB row lock.
  db.queryForObject("SELECT source_key FROM notice_sources WHERE source_key=? FOR UPDATE",String.class,key);
  var rows=db.query("SELECT * FROM notices WHERE id=? AND status='PENDING' FOR UPDATE",mapper,noticeId);
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.CONFLICT,"Notice already reviewed or missing");
  var n=rows.getFirst();
  if(approve){
   if(Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM notices WHERE source_key=? AND status='PUBLISHED' AND created_at>=?)",Boolean.class,key,java.sql.Timestamp.from(n.createdAt()))))throw new ResponseStatusException(HttpStatus.CONFLICT,"A newer revision is already published");
   db.update("UPDATE notices SET status='SUPERSEDED' WHERE source_key=? AND status='PUBLISHED'",key);
  }
  db.update("UPDATE notices SET status=?,reviewed_at=CURRENT_TIMESTAMP(6),reviewed_by=?,published_at=CASE WHEN ? THEN CURRENT_TIMESTAMP(6) ELSE NULL END WHERE id=?",approve?"PUBLISHED":"REJECTED",reviewer,approve,noticeId);
 }
 public void log(String source,String message){db.update("INSERT INTO scan_logs(source_name,message) VALUES(?,?)",source,message);}
 public List<Map<String,Object>> logs(){return db.queryForList("SELECT source_name,message,created_at FROM scan_logs ORDER BY id DESC LIMIT 100");}
 public Map<String,Object> counts(){return db.queryForMap("SELECT COUNT(CASE WHEN status='PENDING' THEN 1 END) AS pending,COUNT(CASE WHEN status='PUBLISHED' THEN 1 END) AS published,COUNT(CASE WHEN status='REJECTED' THEN 1 END) AS rejected FROM notices");}
}
