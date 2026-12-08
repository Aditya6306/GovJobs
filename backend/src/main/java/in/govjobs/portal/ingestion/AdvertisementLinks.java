package in.govjobs.portal.ingestion;

import java.net.URI;
import java.util.*;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/** A reusable matcher. Explicit pairs are reviewed source metadata, not generated job data. */
final class AdvertisementLinks {
 record Match(OfficialSources.Source source,String pdf,String expectedPhrase){}
 record VerifiedPair(String application,String sourceName,String pdf,String expectedPhrase){}
 private static final List<VerifiedPair> VERIFIED=List.of(
  new VerifiedPair("https://ibpsreg.ibps.in/sbirajmoct26/","SBI current openings","https://sbi.bank.in/documents/77530/57941334/30112026_Detail_%2BADV_CRPD_SCO_2026_27_32.pdf/d805baf5-13d7-3374-429c-f72596f259b1","Rajbhasha Adhikari"),
  new VerifiedPair("https://ibpsreg.ibps.in/manitboct26/","MANIT non-teaching recruitment","https://www.manit.ac.in/sites/default/files/documents/Advertisment_for_the_post_of_various_Group_B_and_Group_C_nonteaching_positions.pdf","Non-Teaching Positions")
 );
 static Optional<Match> verified(String application){
  return VERIFIED.stream().filter(p->sameApplication(application,p.application())).findFirst().flatMap(p->
   OfficialSources.ALL.stream().filter(s->s.name().equals(p.sourceName())).findFirst().map(s->new Match(s,p.pdf(),p.expectedPhrase())));
 }
 static boolean sameApplication(String a,String b){
  try{
   URI x=URI.create(a),y=URI.create(b);
   if(!safe(x)||!safe(y)||!x.getHost().equalsIgnoreCase(y.getHost()))return false;
   String xp=path(x),yp=path(y);
   // Query-dependent campaign URLs are only equivalent if their query matches.
   return !xp.isEmpty()&&xp.equals(yp)&&Objects.equals(x.getRawQuery(),y.getRawQuery())
    || !xp.isEmpty()&&xp.equals(yp)&&"ibpsreg.ibps.in".equalsIgnoreCase(x.getHost())&&onlyStat(x.getRawQuery())&&onlyStat(y.getRawQuery());
  }catch(RuntimeException e){return false;}
 }
 private static boolean onlyStat(String q){return q==null||q.matches("stat=[01]");}
 private static String path(URI u){return u.getPath().replaceFirst("/index\\.php$","").replaceFirst("/+$","");}
 private static boolean safe(URI u){return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443);}
 static boolean pdf(String url){
  try{return URI.create(url).getPath().toLowerCase(Locale.ROOT).matches(".*\\.pdf(?:/.*)?");}
  catch(RuntimeException e){return false;}
 }
 static boolean advertisement(String url,String label){
  String combined=(url+" "+label).toLowerCase(Locale.ROOT);
  return pdf(url)&&combined.matches(".*(advertis|adv[_./%+-]|recruitment|notification).*")
   &&!combined.matches(".*(corrigendum|clarification|annexure|biodata|admit.card|answer.key|shortlist|merit.list|interview.schedule|hindi|result|faq|how.to.apply).*");
 }
 static Optional<Match> onIndex(Document doc,OfficialSources.Source source,OfficialFetcher fetcher,String application){
  // The official publisher, not the application provider, must host the PDF.
  if(source.name().startsWith("IBPS"))return Optional.empty();
  Set<String> matches=new LinkedHashSet<>();
  for(var link:doc.select("a[href]")){
   if(!sameApplication(application,link.absUrl("href")))continue;
   for(Element card=link.parent();card!=null&&!Set.of("body","html").contains(card.tagName());card=card.parent()){
    Set<String> pdfs=new LinkedHashSet<>(),applications=new LinkedHashSet<>();
    for(var a:card.select("a[href]")){
     String url=a.absUrl("href").split("#",2)[0];
     if(fetcher.allowedUrl(url,source)&&advertisement(url,a.text())&&!sameHost(url,application))pdfs.add(url);
     if(sameHost(url,application)&&!pdf(url))applications.add(url);
    }
    if(applications.stream().anyMatch(a->!sameApplication(a,application))||pdfs.size()>1)break;
    if(pdfs.size()==1){matches.add(pdfs.iterator().next());break;}
   }
  }
  return matches.size()==1?Optional.of(new Match(source,matches.iterator().next(),"")):Optional.empty();
 }
 /** Follow an explicitly labelled advertisement linked from a public application page.
  * Only previously configured HTTPS hosts are accepted. Ambiguous matches are not guessed. */
 static Optional<Match> fromApplication(Document doc,OfficialFetcher fetcher,List<OfficialSources.Source> sources){
  Map<String,Match> matches=new LinkedHashMap<>();
  for(var a:doc.select("a[href]")){
   String url=a.absUrl("href").split("#",2)[0];
   String label=AiExtractor.normalized(a.text());
   String lower=label.toLowerCase(Locale.ROOT);
   if(!lower.matches(".*(advertis|notification|detailed notice|recruitment notice).*")||!advertisement(url,label))continue;
   var source=sources.stream().filter(s->fetcher.allowedUrl(url,s))
    .sorted(Comparator.comparing(s->!sameHost(s.url(),url))).findFirst();
   if(source.isEmpty())continue;
   matches.putIfAbsent(url,new Match(source.get(),url,""));
  }
  return matches.size()==1?Optional.of(matches.values().iterator().next()):Optional.empty();
 }
 private static boolean sameHost(String a,String b){
  try{return URI.create(a).getHost()!=null&&URI.create(a).getHost().equalsIgnoreCase(URI.create(b).getHost());}
  catch(RuntimeException e){return false;}
 }
 static boolean confirms(String text,Match match,String application,String title){
  String lower=AiExtractor.normalized(text).toLowerCase(Locale.ROOT);
  if(!match.expectedPhrase().isBlank())return lower.contains(match.expectedPhrase().toLowerCase(Locale.ROOT));
  // For discovered pairs insist on distinctive title words in the fetched document, or its exact application URL.
  if(lower.contains(application.toLowerCase(Locale.ROOT)))return true;
  Set<String> words=new HashSet<>(Arrays.asList(title.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")));
  words.removeAll(Set.of("recruitment","various","positions","position","officers","officer","posts","post","online","application","regular","basis","specialist","cadre","the","and","for","2026","2027"));
  words.removeIf(w->w.length()<4);
  return words.size()>=2&&words.stream().allMatch(lower::contains);
 }
}
