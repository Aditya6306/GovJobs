package in.govjobs.portal.ingestion;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SbiAdvertisementMatcherTest {
 private final OfficialFetcher fetcher=new OfficialFetcher();
 private final OfficialSources.Source source=OfficialSources.ALL.stream().filter(s->s.name().equals("SBI current openings")).findFirst().orElseThrow();
 private final String pdf="https://sbi.bank.in/documents/77530/57941334/30112026_Detail_%2BADV_CRPD_SCO_2026_27_32.pdf/uuid";
 @Test void matchesAdvertisementNumber(){
  var doc=Jsoup.parse("<div><a href='"+pdf+"'>English (864 KB)</a></div>",source.url());
  var result=SbiAdvertisementMatcher.match(doc,source,fetcher,"https://ibpsreg.ibps.in/test/","Advertisement No. CRPD/SCO/2026-27/32").orElseThrow();
  assertEquals(pdf,result.pdf());assertEquals("CRPD/SCO/2026-27/32",result.number());
 }
 @Test void matchesSharedCardWithoutExistingNumber(){
  var doc=Jsoup.parse("<section><h3>ADVERTISEMENT NO: CRPD/SCO/2026-27/32</h3><a href='"+pdf+"'>English</a><a href='https://ibpsreg.ibps.in/test/'>Apply Online</a></section>",source.url());
  assertTrue(SbiAdvertisementMatcher.match(doc,source,fetcher,"https://ibpsreg.ibps.in/test/","Recruitment").isPresent());
  assertTrue(SbiAdvertisementMatcher.match(doc,source,fetcher,"https://ibpsreg.ibps.in/other/","Recruitment").isEmpty());
 }
 @Test void rejectsDifferentAdvertisement(){
  var doc=Jsoup.parse("<section><h3>ADVERTISEMENT NO: CRPD/SCO/2026-27/31</h3><a href='"+pdf+"'>English</a><a href='https://ibpsreg.ibps.in/test/'>Apply Online</a></section>",source.url());
  assertTrue(SbiAdvertisementMatcher.match(doc,source,fetcher,"https://ibpsreg.ibps.in/test/","Recruitment").isEmpty());
 }
}
