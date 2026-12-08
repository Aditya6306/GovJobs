package in.govjobs.portal.ingestion;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
class AdvertisementLinksTest {
 @Test void verifiesKnownPairsWithoutGuessing(){
  assertTrue(AdvertisementLinks.verified("https://ibpsreg.ibps.in/manitboct26/index.php?stat=0").isPresent());
  assertTrue(AdvertisementLinks.verified("https://ibpsreg.ibps.in/sbirajmoct26/").isPresent());
  assertTrue(AdvertisementLinks.verified("https://ibpsreg.ibps.in/unknown/").isEmpty());
  assertFalse(AdvertisementLinks.sameApplication("https://example.org/campaign?id=1","https://example.org/campaign?id=2"));
 }
 @Test void matchesUnambiguousOfficialCard(){
  var source=new OfficialSources.Source("Example recruiter","https://example.org/jobs",Set.of("example.org","ibpsreg.ibps.in"));
  var doc=Jsoup.parse("<section><a href='/recruitment-notification.pdf'>Advertisement</a><a href='https://ibpsreg.ibps.in/test/'>Apply</a></section>",source.url());
  var match=AdvertisementLinks.onIndex(doc,source,new OfficialFetcher(),"https://ibpsreg.ibps.in/test/").orElseThrow();
  assertEquals("https://example.org/recruitment-notification.pdf",match.pdf());
  assertTrue(AdvertisementLinks.confirms("Recruitment for network engineer",match,"https://ibpsreg.ibps.in/test/","Network Engineer Recruitment"));
  assertFalse(AdvertisementLinks.confirms("Recruitment for clerk",match,"https://ibpsreg.ibps.in/test/","Network Engineer Recruitment"));
 }
 @Test void refusesAmbiguousDocuments(){
  var source=new OfficialSources.Source("Example recruiter","https://example.org/jobs",Set.of("example.org","ibpsreg.ibps.in"));
  var doc=Jsoup.parse("<section><a href='/recruitment-a.pdf'>Advertisement A</a><a href='/recruitment-b.pdf'>Advertisement B</a><a href='https://ibpsreg.ibps.in/test/'>Apply</a></section>",source.url());
  assertTrue(AdvertisementLinks.onIndex(doc,source,new OfficialFetcher(),"https://ibpsreg.ibps.in/test/").isEmpty());
 }
 @Test void discoversExplicitAdvertisementLinkOnApplicationPage(){
  var official=new OfficialSources.Source("Recruiter","https://example.org/jobs",Set.of("example.org"));
  var application=new OfficialSources.Source("Application provider","https://ibpsreg.ibps.in/",Set.of("ibpsreg.ibps.in"));
  var doc=Jsoup.parse("<a href='https://example.org/recruitment.pdf'>Detailed advertisement</a><a href='https://unapproved.example/advertisement.pdf'>Advertisement</a><a href='/how-to-apply.pdf'>How to apply</a>",application.url());
  var match=AdvertisementLinks.fromApplication(doc,new OfficialFetcher(),java.util.List.of(official,application)).orElseThrow();
  assertEquals("https://example.org/recruitment.pdf",match.pdf());
  assertEquals(official,match.source());
 }
 @Test void directLinkDiscoveryRejectsAmbiguousAdvertisements(){
  var official=new OfficialSources.Source("Recruiter","https://example.org/jobs",Set.of("example.org"));
  var doc=Jsoup.parse("<a href='https://example.org/advertisement-a.pdf'>Advertisement</a><a href='https://example.org/advertisement-b.pdf'>Notification</a>",official.url());
  assertTrue(AdvertisementLinks.fromApplication(doc,new OfficialFetcher(),java.util.List.of(official)).isEmpty());
 }
}
