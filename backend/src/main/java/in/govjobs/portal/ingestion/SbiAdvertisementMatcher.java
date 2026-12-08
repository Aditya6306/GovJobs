package in.govjobs.portal.ingestion;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.net.URI;
import java.util.*;
import java.util.regex.Pattern;

final class SbiAdvertisementMatcher {
 private static final Pattern AD=Pattern.compile("(?i)\\bCRPD\\s*/\\s*([A-Z]+(?:\\s*/\\s*[A-Z]+)?)\\s*/\\s*(20\\d{2}\\s*-\\s*\\d{2})\\s*/\\s*(\\d{1,3})\\b");
 private static final Pattern FILE=Pattern.compile("(?i)CRPD[^A-Z0-9]+([A-Z]+(?:[^A-Z0-9]+[A-Z]+)?)[^A-Z0-9]+(20\\d{2})[^A-Z0-9]+(\\d{2})[^A-Z0-9]+(\\d{1,3})(?!\\d)");
 record Match(String pdf,String number){}
 static String number(String text){
  var m=AD.matcher(text);
  if(!m.find())return "";
  return "CRPD/"+m.group(1).replaceAll("\\s+","").toUpperCase(Locale.ROOT)+"/"+m.group(2).replaceAll("\\s+","")+"/"+m.group(3);
 }
 static String fromFilename(String url){
  try{
   var m=FILE.matcher(URI.create(url).getPath());
   if(!m.find())return "";
   return "CRPD/"+m.group(1).replaceAll("[^A-Za-z]+","/").toUpperCase(Locale.ROOT)+"/"+m.group(2)+"-"+m.group(3)+"/"+m.group(4);
  }catch(RuntimeException ex){return "";}
 }
 static boolean sameApplication(String first,String second){
  try{
   var a=URI.create(first);var b=URI.create(second);
   if(!"https".equals(a.getScheme())||!"https".equals(b.getScheme())||!"ibpsreg.ibps.in".equalsIgnoreCase(a.getHost())||!"ibpsreg.ibps.in".equalsIgnoreCase(b.getHost()))return false;
   if(a.getUserInfo()!=null||b.getUserInfo()!=null||(a.getPort()!=-1&&a.getPort()!=443)||(b.getPort()!=-1&&b.getPort()!=443))return false;
   return a.getPath().replaceFirst("/(?:index\\.php)?$","").equals(b.getPath().replaceFirst("/(?:index\\.php)?$",""))&&!a.getPath().equals("/");
  }catch(RuntimeException ex){return false;}
 }
 static Optional<Match> match(Document doc,OfficialSources.Source source,OfficialFetcher fetcher,String applicationUrl,String previousEvidence){
  String known=number(previousEvidence);
  Map<String,Match> candidates=new LinkedHashMap<>();
  for(var a:doc.select("a[href]")){
   String url=a.absUrl("href").split("#",2)[0];
   if(!fetcher.allowedUrl(url,source)||!DiscoveryService.sbiAdvertisement(source,url,a.text()))continue;
   String n=fromFilename(url);
   if(!known.isEmpty()&&known.equals(n))candidates.put(url,new Match(url,known));
  }
  if(candidates.size()==1)return Optional.of(candidates.values().iterator().next());
  if(candidates.size()>1)return Optional.empty();
  // Require an unambiguous association in a single recruitment card; never match by title alone.
  for(var link:doc.select("a[href]")){
   if(!sameApplication(applicationUrl,link.absUrl("href")))continue;
   for(Element card=link.parent();card!=null&&!card.tagName().equals("body");card=card.parent()){
    Set<String> pdfs=new LinkedHashSet<>();
    for(var a:card.select("a[href]")){
     String url=a.absUrl("href").split("#",2)[0];
     if(fetcher.allowedUrl(url,source)&&DiscoveryService.sbiAdvertisement(source,url,a.text()))pdfs.add(url);
    }
    if(pdfs.size()>1)break;
    if(pdfs.size()!=1)continue;
    String url=pdfs.iterator().next(), cardNumber=number(card.text()), filename=fromFilename(url);
    if(cardNumber.isEmpty())continue;
    if((!known.isEmpty()&&!known.equals(cardNumber))||(!filename.isEmpty()&&!filename.equals(cardNumber)))break;
    candidates.put(url,new Match(url,cardNumber));break;
   }
  }
  return candidates.size()==1?Optional.of(candidates.values().iterator().next()):Optional.empty();
 }
}
