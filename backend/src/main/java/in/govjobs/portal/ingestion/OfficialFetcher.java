package in.govjobs.portal.ingestion;
import crawlercommons.robots.*;
import java.net.*;
import java.net.http.*;
import java.io.*;
import java.time.Duration;
import java.util.*;
import org.springframework.stereotype.Component;
@Component
public class OfficialFetcher {
 private static final String AGENT="GovJobsBot";
 private static final int MAX_BYTES=8*1024*1024;
 private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).followRedirects(HttpClient.Redirect.NEVER).build();
 private final Map<String,BaseRobotRules> robots=new HashMap<>();
 public record Page(byte[] bytes,String contentType,String finalUrl){}
 // Only internally generated messages are safe for the admin log; never expose response bodies.
 static class FetchFailure extends IOException { FetchFailure(String message){super(message);} }
 public boolean allowedUrl(String value,OfficialSources.Source source){
  try{
   var u=URI.create(value);
   return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && source.hosts().contains(u.getHost().toLowerCase(Locale.ROOT)) && u.getUserInfo()==null && (u.getPort()==-1 || u.getPort()==443);
  }catch(Exception e){return false;}
 }
 private HttpResponse<InputStream> request(String url)throws Exception{
  var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25)).header("User-Agent",AGENT+"/1.0").header("Accept","text/html,application/pdf,text/plain").GET().build();
  for(int attempt=0;;attempt++){
   try{return http.send(request,HttpResponse.BodyHandlers.ofInputStream());}
   catch(javax.net.ssl.SSLHandshakeException ex){throw ex;}
   catch(javax.net.ssl.SSLException | java.net.http.HttpTimeoutException ex){
    if(attempt>=1)throw ex;
    Thread.sleep(2000);
   }
  }
 }
 private static boolean redirect(int status){return Set.of(301,302,303,307,308).contains(status);}
 String redirectTarget(String url,String location,OfficialSources.Source source)throws FetchFailure{
  try{
   var target=URI.create(url).resolve(location).toString().split("#",2)[0];
   if(location.isBlank()||!allowedUrl(target,source))throw new FetchFailure("Redirect outside approved HTTPS hosts");
   return target;
  }catch(IllegalArgumentException e){throw new FetchFailure("Invalid redirect location");}
 }
 private BaseRobotRules rules(String url,OfficialSources.Source source)throws Exception{
  var uri=URI.create(url);
  var host="https://"+uri.getHost().toLowerCase(Locale.ROOT);
  if(robots.containsKey(host))return robots.get(host);
  String current=host+"/robots.txt";
  for(int hop=0;hop<=4;hop++){
   var res=request(current);
   try(var input=res.body()){
    if(redirect(res.statusCode())){
     current=redirectTarget(current,res.headers().firstValue("Location").orElse(""),source);
     // A robots redirect must remain a robots file, not a landing/challenge page.
     if(!"/robots.txt".equals(URI.create(current).getPath()))throw new FetchFailure("robots.txt redirected to a non-robots page");
     Thread.sleep(1200);continue;
    }
    BaseRobotRules parsed;
    if(res.statusCode()==404)parsed=new SimpleRobotRules(SimpleRobotRules.RobotRulesMode.ALLOW_ALL);
    else if(res.statusCode()==200){
     byte[] data=input.readNBytes(256*1024+1);
     if(data.length>256*1024)throw new FetchFailure("Oversized robots.txt");
     String contentType=res.headers().firstValue("Content-Type").orElse("");
     if(contentType.toLowerCase(Locale.ROOT).contains("html"))throw new FetchFailure("robots.txt returned HTML instead of rules");
     parsed=new SimpleRobotRulesParser().parseContent(current,data,contentType,AGENT);
    }else throw new FetchFailure("robots.txt unavailable or restricted: HTTP "+res.statusCode());
    robots.put(host,parsed);
    return parsed;
   }
  }
  throw new FetchFailure("Too many robots.txt redirects");
 }
 public void startScan(){robots.clear();}
 public Page fetch(String url,OfficialSources.Source source)throws Exception{
  String current=url;
  for(int hop=0;hop<=4;hop++){
   if(!allowedUrl(current,source))throw new FetchFailure("URL is outside approved official hosts");
   var rule=rules(current,source);
   if(!rule.isAllowed(current))throw new FetchFailure("Disallowed by robots.txt");
   long delay=rule.getCrawlDelay();
   if(delay>60_000)throw new FetchFailure("Crawl delay exceeds scan budget");
   Thread.sleep(Math.max(1200,delay));
   var res=request(current);
   try(var input=res.body()){
    if(redirect(res.statusCode())){
     current=redirectTarget(current,res.headers().firstValue("Location").orElse(""),source);
     continue;
    }
    if(res.statusCode()!=200)throw new FetchFailure("Notice request: HTTP "+res.statusCode());
    byte[] body=input.readNBytes(MAX_BYTES+1);
    if(body.length>MAX_BYTES)throw new FetchFailure("Response exceeds size limit");
    return new Page(body,res.headers().firstValue("Content-Type").orElse(""),current);
   }
  }
  throw new FetchFailure("Too many notice redirects");
 }
}
