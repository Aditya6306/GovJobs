package in.govjobs.portal.ingestion;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DiscoveryServiceTest {
 private final OfficialFetcher fetcher=new OfficialFetcher();
 private final OfficialSources.Source source=OfficialSources.ALL.getFirst();
 @Test void collectsNoticeLinksNotNavigation(){
  var doc=Jsoup.parse("<nav><a href='/navigation'>Recruitment information page</a></nav><main><a href='/notice.pdf'>Notification for Officer Recruitment</a><table><tr><td>Advertisement No. 14 - 2026</td><td><a href='/ad.pdf'>View</a></td></tr></table></main>",source.url());
  var candidates=DiscoveryService.candidates(doc,source,fetcher);
  assertEquals(2,candidates.size());
  assertTrue(candidates.containsKey("https://www.upsc.gov.in/ad.pdf"));
 }
 @Test void extractsExamDocumentFromTable(){
  var doc=Jsoup.parse("<main><table><tr><td>Combined Defence Services Examination (I), 2027</td><td><a href='/exam.pdf'>View</a></td></tr></table></main>",source.url());
  assertTrue(DiscoveryService.candidates(doc,source,fetcher).containsKey("https://www.upsc.gov.in/exam.pdf"));
 }
 @Test void sbiPrefersEnglishAdvertisements(){
  var sbi=OfficialSources.ALL.stream().filter(s->s.name().equals("SBI current openings")).findFirst().orElseThrow();
  var doc=Jsoup.parse("<main><a href='/documents/77530/Detail_ADV.pdf/uuid'>English (864 KB)</a><a href='/documents/77530/Hindi_ADV.pdf/uuid'>Hindi</a><a href='https://ibpsreg.ibps.in/example/'>Apply online</a><a href='/documents/77530/BIODATA.pdf/uuid'>English</a></main>",sbi.url());
  var found=DiscoveryService.candidates(doc,sbi,fetcher);
  assertEquals(1,found.size());assertTrue(found.containsKey("https://sbi.bank.in/documents/77530/Detail_ADV.pdf/uuid"));
 }
 @Test void allowsOnlyApprovedHttpsRedirects()throws Exception{
  assertEquals("https://upsc.gov.in/notice",fetcher.redirectTarget(source.url(),"https://upsc.gov.in/notice",source));
  assertThrows(OfficialFetcher.FetchFailure.class,()->fetcher.redirectTarget(source.url(),"https://example.org/notice",source));
  assertThrows(OfficialFetcher.FetchFailure.class,()->fetcher.redirectTarget(source.url(),"http://www.upsc.gov.in/notice",source));
 }
 @Test void safeDiagnosticDoesNotExposeProviderResponse(){
  assertEquals("robots.txt unavailable or restricted: HTTP 403",DiscoveryService.describe(new OfficialFetcher.FetchFailure("robots.txt unavailable or restricted: HTTP 403")));
  assertEquals("IOException",DiscoveryService.describe(new java.io.IOException("secret")));
 }
}
