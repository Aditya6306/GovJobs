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
 private static final Pattern NOTICE=Pattern.compile("recruit|vacanc|advertisement|exam(?:ination)?(?: notice| notification)?|admit card|e-admit|hall ticket|call letter|result|answer key|provisional allotment|scores of",Pattern.CASE_INSENSITIVE);
 private static final Pattern SENSITIVE=Pattern.compile("result|admit.card|hall.ticket|call.letter|merit.list|shortlist|selected candidates|provisional allotment|scores of|marks information|applicants.? list|interview schedule|roll number",Pattern.CASE_INSENSITIVE);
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
   store.log("Discovery","Scan started");
   enrichVerifiedApplications();
   for(var source:OfficialSources.ALL){
    int drafts=0,failed=0,checked=0;
    try{
     var page=fetcher.fetch(source.url(),source);
     var doc=Jsoup.parse(new String(page.bytes(),StandardCharsets.UTF_8),page.finalUrl());
     Set<String> enriched=new HashSet<>();
     enriched=enrichApplicationsFromIndex(doc,source);
     if(source.name().equals("SBI current openings"))enriched.addAll(enrichPendingSbi(doc,source));
     Map<String,String> candidates=candidates(doc,source,fetcher);
     candidates.keySet().removeAll(enriched);
     for(var entry:candidates.entrySet()){
      checked++;
      try{if(ingest(source,entry.getKey(),entry.getValue()))drafts++; else store.log(source.name(),"Candidate not drafted: duplicate, unsupported document, or AI validation rejected");}
      catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
      catch(Exception ex){failed++;store.log(source.name(),"Candidate skipped: "+describe(ex));}
     }
     store.log(source.name(),"Checked "+checked+" links; "+drafts+" new drafts; "+failed+" failures. Empty scans may indicate a dynamic or changed website.");
    }catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
    catch(Exception ex){store.log(source.name(),"Source failed: "+describe(ex));}
   }
   store.log("Discovery","Scan completed");
  }catch(InterruptedException ex){
   Thread.currentThread().interrupt();
  }finally{running.set(false);}
 }
 static String describe(Exception ex){
  if(ex instanceof OfficialFetcher.FetchFailure)return ex.getMessage();
  if(ex instanceof javax.net.ssl.SSLHandshakeException)return "TLS handshake failed; check Java trust store, server certificate and network settings";
  if(ex instanceof javax.net.ssl.SSLException)return "TLS/SSL connection failed; certificate validation remains enabled";
  if(ex instanceof java.net.http.HttpTimeoutException)return "Official website request timed out";
  if(ex instanceof org.springframework.web.client.RestClientResponseException api)return "AI provider HTTP "+api.getStatusCode().value();
  if(ex instanceof org.springframework.web.client.ResourceAccessException)return "AI provider connection or read timeout";
  if(ex instanceof AiExtractor.InvalidResponse)return ex.getMessage();
  if(ex instanceof org.springframework.web.client.RestClientException)return "AI provider response could not be read or decoded";
  return ex.getClass().getSimpleName();
 }
 static Map<String,String> candidates(Document doc,OfficialSources.Source source,OfficialFetcher fetcher){
  doc.select("script,style,nav,header,footer").remove();
  var main=doc.selectFirst("main,article");
  var root=main==null?doc:main;
  Map<String,String> candidates=new LinkedHashMap<>();
  for(var a:root.select("a[href]")){
   String url=a.absUrl("href").split("#",2)[0];
   String label=AiExtractor.normalized(a.text());
   if(source.name().equals("SBI current openings")){
    if(!sbiAdvertisement(source,url,label))continue;
    label="Recruitment advertisement";
   }
   if(!NOTICE.matcher(label).find()){
    var row=a.closest("tr");
    if(row!=null && url.toLowerCase(Locale.ROOT).matches(".*\\.pdf(?:[?].*)?"))label=AiExtractor.normalized(row.text());
   }
   if(url.equals(source.url())||url.equals(doc.location())||label.length()<12||label.length()>1000||!fetcher.allowedUrl(url,source)||!NOTICE.matcher(label).find())continue;
   if(label.matches("(?i).*(fraudulent websites|caution notice|uploading documents).*"))continue;
   candidates.putIfAbsent(url,label);
   if(candidates.size()>=20)break;
  }
  return candidates;
 }
 // SBI publishes English advertisements under /documents/ with ADV in the filename.
 // Do not follow generic application, biodata, interview schedule or image links from this source.
 static boolean sbiAdvertisement(OfficialSources.Source source,String url,String label){
  if(!source.name().equals("SBI current openings"))return false;
  try{
   var uri=java.net.URI.create(url);String host=uri.getHost();String path=uri.getPath().toLowerCase(Locale.ROOT);
   return Set.of("sbi.bank.in","www.sbi.bank.in","sbi.co.in","www.sbi.co.in").contains(host)
    && path.startsWith("/documents/") && path.matches(".*(?:adv|advertisement)[^/]*\\.pdf(?:/.*)?")
    && label.toLowerCase(Locale.ROOT).contains("english");
  }catch(RuntimeException ex){return false;}

 }
 private void enrichVerifiedApplications()throws InterruptedException{
  var rows=store.applicationJobsNeedingEnrichment();
  store.log("Enrichment","Checking "+rows.size()+" pending or published application listings for full advertisements");
  for(var row:rows){
   var notice=(in.govjobs.portal.notices.Notice)row.get("notice");
   String title=notice.title();
   var match=AdvertisementLinks.verified(notice.sourceUrl());
   if(match.isPresent()){
    store.log("Enrichment","Known advertisement match: "+title);
    if(enrichMatched(row,match.get()))continue;
   }
   try{
    var source=OfficialSources.ALL.stream().filter(s->s.name().equals(notice.sourceName())&&fetcher.allowedUrl(notice.sourceUrl(),s)).findFirst();
    if(source.isEmpty()){
     store.log("Enrichment","No approved application source for: "+title);
     continue;
    }
    var page=fetcher.fetch(notice.sourceUrl(),source.get());
    if(!page.contentType().toLowerCase(Locale.ROOT).contains("html")){
     store.log("Enrichment","Application source is not HTML: "+title);continue;
    }
    var doc=Jsoup.parse(new String(page.bytes(),StandardCharsets.UTF_8),page.finalUrl());
    var linked=AdvertisementLinks.fromApplication(doc,fetcher,OfficialSources.ALL);
    if(linked.isEmpty()){
     store.log("Enrichment","No unique approved advertisement link on application page; checking recruitment indexes: "+title);
     continue;
    }
    store.log("Enrichment","Advertisement link discovered on application page: "+title);
    if(!enrichMatched(row,linked.get()))store.log("Enrichment","Linked advertisement not validated: "+title);
   }catch(InterruptedException ex){throw ex;}
   catch(Exception ex){store.log("Enrichment","Application link discovery failed for "+title+": "+describe(ex));}
  }
 }
 private Set<String> enrichApplicationsFromIndex(Document doc,OfficialSources.Source source)throws InterruptedException{
  Set<String> used=new HashSet<>();
  for(var row:store.applicationJobsNeedingEnrichment()){
   var notice=(in.govjobs.portal.notices.Notice)row.get("notice");
   var match=AdvertisementLinks.onIndex(doc,source,fetcher,notice.sourceUrl());
   if(match.isPresent()&&enrichMatched(row,match.get()))used.add(match.get().pdf());
  }
  return used;
 }
 private Optional<AiExtractor.Extracted> extractOrReuse(OfficialFetcher.Page page,String pdfText,String applicationUrl,String sourceName)throws Exception{
  String documentHash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(page.bytes()));
  var cached=store.extractedDocument(page.finalUrl(),documentHash);
  if(cached.isPresent()){
   var n=(in.govjobs.portal.notices.Notice)cached.get().get("notice");
   String evidence=(String)cached.get().get("evidence");
   if(n.details() instanceof com.fasterxml.jackson.databind.node.ObjectNode fields){
    var candidate=fields.deepCopy();
    candidate.put("title",n.title());candidate.put("kind",n.kind());
    var result=ai.validate(candidate,evidence,List.of(applicationUrl));
    if(result.isPresent()){
     var details=result.get().details();
     if(details.hasNonNull("eligibility")&&(details.hasNonNull("vacancies")||details.hasNonNull("ageLimit")||details.hasNonNull("applicationFee"))){
      if(fields.path("partialEvidence").asBoolean())details.put("partialEvidence",true);
      store.log(sourceName,"Reusing evidence-validated extraction of identical official PDF");
      return result;
     }
    }
   }
  }
  return ai.extract(pdfText,List.of(applicationUrl));
 }
 private boolean enrichMatched(Map<String,Object> row,AdvertisementLinks.Match match)throws InterruptedException{
  var notice=(in.govjobs.portal.notices.Notice)row.get("notice");
  String original=(String)row.get("evidence");
  try{
   var page=fetcher.fetch(match.pdf(),match.source());
   String pdfText;boolean partial;
   try(var pdf=Loader.loadPDF(page.bytes())){
    int pages=pdf.getNumberOfPages();
    var stripper=new PDFTextStripper();stripper.setSortByPosition(true);
    stripper.setStartPage(1);stripper.setEndPage(Math.min(pages,30));
    pdfText=AiExtractor.normalized(stripper.getText(pdf));partial=pages>30;
   }
   if(!AdvertisementLinks.confirms(pdfText,match,notice.sourceUrl(),notice.title()))throw new OfficialFetcher.FetchFailure("PDF identity could not be confirmed");
   if(Pattern.compile("(?i)\\b(?:roll|registration)\\s*(?:no\\.?|number)\\s*[:.-]?\\s*\\d{5,}").matcher(pdfText).find())throw new OfficialFetcher.FetchFailure("Possible candidate data; PDF excluded from AI");
   if(pdfText.length()>45000){pdfText=pdfText.substring(0,45000);partial=true;}
   String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((notice.id()+"|"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(page.bytes()))).getBytes(StandardCharsets.UTF_8)));
   if(store.seen(notice.sourceUrl(),hash))return false;
   var extracted=extractOrReuse(page,pdfText,notice.sourceUrl(),match.source().name());
   if(extracted.isEmpty()||!extracted.get().kind().equals("JOB"))throw new OfficialFetcher.FetchFailure("AI could not validate recruitment PDF");
   var e=extracted.get();var details=e.details();
   if(!details.hasNonNull("eligibility")||(!details.hasNonNull("vacancies")&&!details.hasNonNull("ageLimit")&&!details.hasNonNull("applicationFee")))throw new OfficialFetcher.FetchFailure("Matched PDF lacks validated eligibility or other core fields");
   details.put("officialNotificationUrl",page.finalUrl());
   details.put("applyUrl",notice.sourceUrl());
   details.put("enriched",true);
   if(partial)details.put("partialEvidence",true);
   for(String field:List.of("applicationStart","deadline","deadlineIso")){
    if(notice.details().hasNonNull(field))details.set(field,notice.details().get(field));
   }

   String evidence="Original application page: "+notice.sourceUrl()+"\n"+original+"\n\nMatched official advertisement: "+page.finalUrl()+"\n"+e.evidence();
   boolean saved=store.createEnrichmentRevision(notice.id(),hash,details,evidence);
   if(saved)store.log(match.source().name(),"Enriched revision awaiting approval: "+notice.title());
   return saved;
  }catch(InterruptedException ex){throw ex;}
  catch(Exception ex){store.log(match.source().name(),"Enrichment skipped for "+notice.title()+": "+describe(ex));return false;}
 }
 private Set<String> enrichPendingSbi(Document index,OfficialSources.Source source)throws InterruptedException{
  Set<String> used=new HashSet<>();
  for(var row:store.applicationJobsNeedingEnrichment()){
   var notice=(in.govjobs.portal.notices.Notice)row.get("notice");
   String original=(String)row.get("evidence");
   var match=SbiAdvertisementMatcher.match(index,source,fetcher,notice.sourceUrl(),original);
   if(match.isEmpty())continue;
   var found=match.get();
   try{
    var page=fetcher.fetch(found.pdf(),source);
    String pdfText;boolean partial;
    try(var pdf=Loader.loadPDF(page.bytes())){
     int pages=pdf.getNumberOfPages();
     var stripper=new PDFTextStripper();stripper.setStartPage(1);stripper.setEndPage(Math.min(pages,30));
     pdfText=AiExtractor.normalized(stripper.getText(pdf));partial=pages>30;
    }
    if(!found.number().equals(SbiAdvertisementMatcher.number(pdfText)))throw new OfficialFetcher.FetchFailure("Advertisement number did not match PDF");
    if(pdfText.length()>45000){pdfText=pdfText.substring(0,45000);partial=true;}
    if(Pattern.compile("(?i)\\b(?:roll|registration)\\s*(?:no\\.?|number)\\s*[:.-]?\\s*\\d{5,}").matcher(pdfText).find())throw new OfficialFetcher.FetchFailure("Possible candidate data; PDF excluded from AI");
    String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((notice.id()+"|"+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(page.bytes()))).getBytes(StandardCharsets.UTF_8)));
   if(store.seen(notice.sourceUrl(),hash))continue;
   var extracted=extractOrReuse(page,pdfText,notice.sourceUrl(),source.name());
    if(extracted.isEmpty()||!extracted.get().kind().equals("JOB"))throw new OfficialFetcher.FetchFailure("AI could not validate matched recruitment PDF");
    var e=extracted.get();var details=e.details();
    if(!details.hasNonNull("eligibility")||(!details.hasNonNull("vacancies")&&!details.hasNonNull("ageLimit")&&!details.hasNonNull("applicationFee")))throw new OfficialFetcher.FetchFailure("Matched PDF extraction incomplete; existing draft preserved");
    details.put("advertisementNumber",found.number());
    details.put("employer","State Bank of India");
    details.put("officialNotificationUrl",page.finalUrl());
    details.put("applyUrl",notice.sourceUrl());
    details.put("enriched",true);
    if(partial)details.put("partialEvidence",true);
    for(String field:List.of("applicationStart","deadline","deadlineIso")){
     if(notice.details().hasNonNull(field))details.set(field,notice.details().get(field));
    }
 
    String evidence="Original application page: "+notice.sourceUrl()+"\n"+original+"\n\nMatched SBI advertisement: "+page.finalUrl()+"\n"+e.evidence();
    if(store.createEnrichmentRevision(notice.id(),hash,details,evidence)){
     used.add(found.pdf());
     store.log(source.name(),"Enriched revision awaiting approval for advertisement "+found.number());
    }
   }catch(InterruptedException ex){throw ex;}
   catch(Exception ex){store.log(source.name(),"Enrichment skipped: "+describe(ex));}
  }
  return used;
 }
 private boolean ingest(OfficialSources.Source source,String url,String label)throws Exception{
  var page=fetcher.fetch(url,source);
  url=page.finalUrl();
  String text;List<String> links=new ArrayList<>();
  boolean partial=false;
  boolean sensitive=SENSITIVE.matcher(label).find();
  if(sensitive){
   // Avoid sending candidate-level result and admit-card data to the model.
   text=label;
  }else if(page.contentType().toLowerCase(Locale.ROOT).contains("pdf")||java.net.URI.create(url).getPath().toLowerCase(Locale.ROOT).matches(".*\\.pdf(?:/.*)?")){
   try(var pdf=Loader.loadPDF(page.bytes())){
    var stripper=new PDFTextStripper();
    int pages=pdf.getNumberOfPages();
    // Keep resource use bounded; long advertisements are reviewed with explicit partial evidence.
    int last=Math.min(pages,50);
    if(pages>50){last=12;partial=true;}
    stripper.setStartPage(1);stripper.setEndPage(last);
    text=label+" "+stripper.getText(pdf);
    if(partial)store.log(source.name(),"Long PDF ("+pages+" pages): processing first "+last+" pages; full document requires review");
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
  if(evidence.length()<20)return false;
  if(evidence.length()>45000){evidence=evidence.substring(0,45000);partial=true;}
  // Do not send likely candidate lists to a third-party AI provider even when the link is ambiguous.
  if(!sensitive && Pattern.compile("(?i)\\b(?:roll|registration)\\s*(?:no\\.?|number)\\s*[:.-]?\\s*\\d{5,}").matcher(evidence).find()){
   evidence=AiExtractor.normalized(label);partial=true;
  }
  String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(page.bytes()));
  if(store.seen(url,hash))return false;
  var extracted=ai.extract(evidence,links);
  if(extracted.isEmpty())return false;
  var e=extracted.get();
  if(partial)e.details().put("partialEvidence",true);
  if(e.kind().equals("JOB")&&!sensitive&&(page.contentType().toLowerCase(Locale.ROOT).contains("pdf")||AdvertisementLinks.pdf(url)))e.details().put("officialNotificationUrl",url);
  if(e.kind().equals("JOB")&&"ibpsreg.ibps.in".equalsIgnoreCase(java.net.URI.create(url).getHost())){
   e.details().put("applicationOnly",true);
   e.details().put("applyUrl",url);
  }
  return store.draft(source.name(),url,hash,e.title(),e.kind(),e.details(),e.evidence());
 }
}
