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
 public record Page(byte[] bytes,String contentType){}
 public boolean allowedUrl(String value,OfficialSources.Source source){
  try{
   var u=URI.create(value);
   return "https".equalsIgnoreCase(u.getScheme()) && u.getHost()!=null && source.hosts().contains(u.getHost().toLowerCase(Locale.ROOT)) && u.getUserInfo()==null && (u.getPort()==-1 || u.getPort()==443);
  }catch(Exception e){return false;}
 }
 private HttpResponse<InputStream> request(String url)throws Exception{
  return http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25)).header("User-Agent",AGENT+"/1.0").header("Accept","text/html,application/pdf,text/plain").GET().build(),HttpResponse.BodyHandlers.ofInputStream());
 }
 private BaseRobotRules rules(String url)throws Exception{
  var uri=URI.create(url);
  var host="https://"+uri.getHost();
  if(robots.containsKey(host))return robots.get(host);
  var res=request(host+"/robots.txt");
  try(var input=res.body()){
   BaseRobotRules parsed;
   if(res.statusCode()==404)parsed=new SimpleRobotRules(SimpleRobotRules.RobotRulesMode.ALLOW_ALL);
   else if(res.statusCode()==200){
    byte[] data=input.readNBytes(256*1024+1);
    if(data.length>256*1024)throw new IOException("Oversized robots.txt");
    parsed=new SimpleRobotRulesParser().parseContent(host+"/robots.txt",data,res.headers().firstValue("Content-Type").orElse("text/plain"),AGENT);
   }else throw new IOException("robots.txt unavailable or restricted: "+res.statusCode());
   robots.put(host,parsed);
   return parsed;
  }
 }
 public void startScan(){robots.clear();}
 public Page fetch(String url,OfficialSources.Source source)throws Exception{
  if(!allowedUrl(url,source))throw new IOException("URL is outside approved official hosts");
  var rule=rules(url);
  if(!rule.isAllowed(url))throw new IOException("Disallowed by robots.txt");
  long delay=rule.getCrawlDelay();
  if(delay>60_000)throw new IOException("Crawl delay exceeds scan budget");
  Thread.sleep(Math.max(1200,delay));
  var res=request(url);
  try(var input=res.body()){
   if(res.statusCode()!=200)throw new IOException("HTTP "+res.statusCode()+" (redirects not followed)");
   byte[] body=input.readNBytes(MAX_BYTES+1);
   if(body.length>MAX_BYTES)throw new IOException("Response exceeds size limit");
   return new Page(body,res.headers().firstValue("Content-Type").orElse(""));
  }
 }
}
