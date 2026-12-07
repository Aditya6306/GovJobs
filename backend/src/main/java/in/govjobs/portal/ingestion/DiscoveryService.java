package in.govjobs.portal.ingestion;
import in.govjobs.portal.notices.NoticeStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
@Service
public class DiscoveryService {
 private static final Pattern NOTICE=Pattern.compile("recruit|vacanc|advertisement|exam(?:ination)? notice|admit card|e-admit|hall ticket|result|answer key",Pattern.CASE_INSENSITIVE);
 private static final Pattern SENSITIVE=Pattern.compile("result|admit.card|hall.ticket|merit.list|shortlist|selected candidates",Pattern.CASE_INSENSITIVE);
 private final OfficialFetcher fetcher;private final AiExtractor ai;private final NoticeStore store;private final boolean enabled;
 private final AtomicBoolean running=new AtomicBoolean();
 private final java.util.concurrent.ExecutorService manualExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
 @jakarta.annotation.PreDestroy public void stop(){manualExecutor.shutdownNow();}
 public boolean requestScan(){
  if(!enabled||!ai.enabled()||!running.compareAndSet(false,true))return false;
  try{manualExecutor.execute(this::runScan);return true;}catch(RuntimeException ex){running.set(false);throw ex;}
 }
 public DiscoveryService(OfficialFetcher fetcher,AiExtractor ai,NoticeStore store,@Value("${govjobs.crawl.enabled}") boolean enabled){this.fetcher=fetcher;this.ai=ai;this.store=store;this.enabled=enabled;}
 public Map<String,Object> status(){return Map.of("enabled",enabled,"aiConfigured",ai.enabled(),"running",running.get(),"sources",OfficialSources.ALL);}
 @Scheduled(fixedDelayString="${govjobs.crawl.interval}",initialDelay=15000)
 public void scheduled(){if(enabled&&ai.enabled())scan();}
 public void scan(){
  if(!enabled||!ai.enabled()||!running.compareAndSet(false,true))return;
  runScan();
 }
 private void runScan(){
  try{
   fetcher.startScan();
   for(var source:OfficialSources.ALL){
    int drafts=0,failed=0,checked=0;
    try{
     var page=fetcher.fetch(source.url(),source);
     var doc=Jsoup.parse(new String(page.bytes(),StandardCharsets.UTF_8),source.url());
     Map<String,String> candidates=new LinkedHashMap<>();
     for(var a:doc.select("a[href]")){
      String url=a.absUrl("href").split("#",2)[0];String label=AiExtractor.normalized(a.text());
      if(url.equals(source.url())||label.isBlank()||!fetcher.allowedUrl(url,source)||!NOTICE.matcher(label).find())continue;
      candidates.putIfAbsent(url,label);
      if(candidates.size()>=20)break;
     }
     for(var entry:candidates.entrySet()){
      checked++;
      try{if(ingest(source,entry.getKey(),entry.getValue()))drafts++;}
      catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
      catch(Exception ex){failed++;store.log(source.name(),"Candidate skipped: "+ex.getClass().getSimpleName());}
     }
     store.log(source.name(),"Checked "+checked+" links; "+drafts+" new drafts; "+failed+" failures. Empty scans may indicate a dynamic or changed website.");
    }catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
    catch(Exception ex){store.log(source.name(),"Source failed: "+ex.getClass().getSimpleName());}
   }
  }finally{running.set(false);}
 }
 private boolean ingest(OfficialSources.Source source,String url,String label)throws Exception{
  var page=fetcher.fetch(url,source);
  String text;List<String> links=new ArrayList<>();
  boolean sensitive=SENSITIVE.matcher(label).find();
  if(sensitive){
   // Avoid sending candidate-level result and admit-card data to the model.
   text=label;
  }else if(page.contentType().toLowerCase(Locale.ROOT).contains("pdf")||url.toLowerCase(Locale.ROOT).endsWith(".pdf")){
   try(var pdf=Loader.loadPDF(page.bytes())){
    if(pdf.getNumberOfPages()>50)throw new IllegalArgumentException("Document too large for automated review");
    var stripper=new PDFTextStripper();
    text=label+" "+stripper.getText(pdf);
   }
  }else if(page.contentType().toLowerCase(Locale.ROOT).contains("html")){
   Document doc=Jsoup.parse(new String(page.bytes(),StandardCharsets.UTF_8),url);
   doc.select("script,style,nav,header,footer").remove();
   var main=doc.selectFirst("main,article");
   text=label+" "+(main==null?doc.body().text():main.text());
   for(var a:doc.select("a[href]")){
    String link=a.absUrl("href");
    if(a.text().toLowerCase(Locale.ROOT).matches(".*(apply|registration|download|login).*")&&fetcher.allowedUrl(link,source)&&!links.contains(link)&&links.size()<30)links.add(link);
   }
  }else return false;
  String evidence=AiExtractor.normalized(text);
  if(evidence.length()<20||evidence.length()>45000)return false;
  String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(page.bytes()));
  if(store.seen(url,hash))return false;
  var extracted=ai.extract(evidence,links);
  if(extracted.isEmpty())return false;
  var e=extracted.get();
  return store.draft(source.name(),url,hash,e.title(),e.kind(),e.details(),e.evidence());
 }
}
