package in.govjobs.portal.notices;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={"govjobs.admin.password=integration-test-only-password","govjobs.crawl.enabled=false"})
@EnabledIfEnvironmentVariable(named="RUN_MYSQL_TESTS",matches="true")
class MySqlNoticeStoreTest {
 @DynamicPropertySource static void database(DynamicPropertyRegistry props){
  String url=System.getenv("TEST_DB_URL");
  if(url==null || !url.matches("jdbc:mysql://[^/]+/govjobs_test(?:[?].*)?"))throw new IllegalStateException("Use a dedicated govjobs_test database");
  props.add("spring.datasource.url",()->url);
  props.add("spring.datasource.username",()->System.getenv("TEST_DB_USER"));
  props.add("spring.datasource.password",()->System.getenv("TEST_DB_PASSWORD"));
 }
 @Autowired NoticeStore store;
 @Autowired ObjectMapper json;
 private UUID pendingId(String url,String title){
  return store.pending().stream().map(row->(Notice)row.get("notice"))
   .filter(n->n.sourceUrl().equals(url)&&n.title().equals(title)).findFirst().orElseThrow().id();
 }
 private boolean draft(String url,String hash,String title,String deadline){
  var data=json.createObjectNode().put("eligibility","Bachelor degree");
  if(deadline!=null)data.put("deadlineIso",deadline);
  return store.draft("Test source",url,hash,title,"JOB",data,"Test evidence");
 }
 @Test void draftApprovalAndRevision()throws Exception{
  String url="https://example.invalid/"+UUID.randomUUID();
  String hash="a".repeat(64);
  assertTrue(draft(url,hash,"First recruitment notice",null));
  assertFalse(draft(url,hash,"Duplicate notice",null));
  UUID first=pendingId(url,"First recruitment notice");
  assertThrows(ResponseStatusException.class,()->store.detail(first));
  assertTrue(store.seen(url,hash));
  store.review(first,true,"test-admin");
  assertEquals("First recruitment notice",store.detail(first).title());
  assertTrue(store.published("JOB","Bachelor degree",0,100).stream().anyMatch(n->n.id().equals(first)));
  Thread.sleep(5);
  assertTrue(draft(url,"b".repeat(64),"Corrected recruitment notice",null));
  UUID second=pendingId(url,"Corrected recruitment notice");
  store.review(second,true,"test-admin");
  assertThrows(ResponseStatusException.class,()->store.detail(first));
  assertEquals(second,store.detail(second).id());
  assertThrows(ResponseStatusException.class,()->store.review(second,true,"test-admin"));
 }
 @Test void expiredAndRejectedNotListed(){
  String url="https://example.invalid/"+UUID.randomUUID();
  assertTrue(draft(url,"c".repeat(64),"Expired recruitment notice","2000-01-01"));
  UUID expired=pendingId(url,"Expired recruitment notice");
  store.review(expired,true,"test-admin");
  assertTrue(store.published("JOB","Expired recruitment notice",0,100).stream().noneMatch(n->n.id().equals(expired)));
  assertTrue(draft(url,"d".repeat(64),"Rejected recruitment notice",null));
  UUID rejected=pendingId(url,"Rejected recruitment notice");
  store.review(rejected,false,"test-admin");
  assertThrows(ResponseStatusException.class,()->store.detail(rejected));
 }
 @Test void concurrentApprovalMaintainsSingleLiveRevision()throws Exception{
  String url="https://example.invalid/"+UUID.randomUUID();
  assertTrue(draft(url,"e".repeat(64),"Concurrent first notice",null));
  UUID first=pendingId(url,"Concurrent first notice");
  Thread.sleep(5);
  assertTrue(draft(url,"f".repeat(64),"Concurrent second notice",null));
  UUID second=pendingId(url,"Concurrent second notice");
  try(var executor=Executors.newFixedThreadPool(2)){
   var gate=new CountDownLatch(1);
   var a=executor.submit(()->{gate.await();try{store.review(first,true,"test-admin");}catch(ResponseStatusException ex){assertEquals(409,ex.getStatusCode().value());}return null;});
   var b=executor.submit(()->{gate.await();store.review(second,true,"test-admin");return null;});
   gate.countDown();a.get(15,TimeUnit.SECONDS);b.get(15,TimeUnit.SECONDS);
  }
  assertThrows(ResponseStatusException.class,()->store.detail(first));
  assertEquals(second,store.detail(second).id());
 }
 @Test void publishedApplicationCanBeEnrichedWithoutAutomaticPublication(){
  String url="https://ibpsreg.ibps.in/test-"+UUID.randomUUID()+"/";
  String title="Published application notice";
  assertTrue(draft(url,"1".repeat(64),title,null));
  UUID old=pendingId(url,title);
  store.review(old,true,"test-admin");
  assertTrue(store.applicationJobsNeedingEnrichment().stream().anyMatch(row->((Notice)row.get("notice")).id().equals(old)));
  var improved=json.createObjectNode().put("eligibility","Verified degree").put("officialNotificationUrl","https://example.invalid/advertisement.pdf");
  assertTrue(store.createEnrichmentRevision(old,"2".repeat(64),improved,"Verified evidence"));
  UUID next=pendingId(url,title);
  assertEquals("Bachelor degree",store.detail(old).details().path("eligibility").asText());
  assertThrows(ResponseStatusException.class,()->store.detail(next));
  assertFalse(store.createEnrichmentRevision(old,"3".repeat(64),improved,"Duplicate revision"));
  assertTrue(store.applicationJobsNeedingEnrichment().stream().noneMatch(row->((Notice)row.get("notice")).id().equals(old)));
  store.review(next,false,"test-admin");
  assertEquals(old,store.detail(old).id());
  assertFalse(store.createEnrichmentRevision(old,"2".repeat(64),improved,"Previously rejected revision"));
  assertTrue(store.createEnrichmentRevision(old,"4".repeat(64),improved,"New evidence"));
  UUID approved=pendingId(url,title);
  store.review(approved,true,"test-admin");
  assertEquals("Verified degree",store.detail(approved).details().path("eligibility").asText());
  assertThrows(ResponseStatusException.class,()->store.detail(old));
 }
 @Test void cachedExtractionRequiresExactUrlAndHashAndExcludesRejected(){
  String url="https://example.invalid/"+UUID.randomUUID()+"/notice.pdf";
  String title="Official PDF recruitment";
  String hash="5".repeat(64);
  assertTrue(draft(url,hash,title,null));
  var match=store.extractedDocument(url,hash).orElseThrow();
  assertEquals(title,((Notice)match.get("notice")).title());
  assertTrue(store.extractedDocument(url,"6".repeat(64)).isEmpty());
  assertTrue(store.extractedDocument(url+"?different",hash).isEmpty());
  store.review(pendingId(url,title),false,"test-admin");
  assertTrue(store.extractedDocument(url,hash).isEmpty());
 }
}
