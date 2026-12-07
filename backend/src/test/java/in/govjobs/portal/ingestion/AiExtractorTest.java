package in.govjobs.portal.ingestion;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
class AiExtractorTest {
 private final ObjectMapper json=new ObjectMapper();
 private final AiExtractor ai=new AiExtractor(json,"","https://api.openai.com/v1","test");
 @Test void retriesTemporaryProviderFailuresOnly(){
  assertTrue(AiExtractor.retryable(503));assertTrue(AiExtractor.retryable(502));assertTrue(AiExtractor.retryable(504));
  assertFalse(AiExtractor.retryable(429));assertFalse(AiExtractor.retryable(401));assertFalse(AiExtractor.retryable(403));
 }
 @Test void rejectsInventedTitle()throws Exception{
  var data=json.readTree("{\"kind\":\"JOB\",\"title\":\"Fake recruitment\"}");
  assertTrue(ai.validate(data,"Official examination notice",List.of()).isEmpty());
 }
 @Test void removesUnsupportedFieldsAndLinks()throws Exception{
  var data=json.readTree("{\"kind\":\"JOB\",\"title\":\"Officer recruitment\",\"eligibility\":\"Bachelor degree\",\"vacancies\":\"500 vacancies\",\"applyUrl\":\"https://fake.example\"}");
  var result=ai.validate(data,"Officer recruitment. Bachelor degree required.",List.of()).orElseThrow();
  assertEquals("Bachelor degree",result.details().path("eligibility").asText());
  assertFalse(result.details().has("vacancies"));assertFalse(result.details().has("applyUrl"));
 }
 @Test void rejectsUnapprovedDomains(){
  var f=new OfficialFetcher();var s=OfficialSources.ALL.getFirst();
  assertTrue(f.allowedUrl("https://www.upsc.gov.in/notice.pdf",s));
  assertFalse(f.allowedUrl("https://www.upsc.gov.in.evil.example/notice.pdf",s));
  assertFalse(f.allowedUrl("http://www.upsc.gov.in/notice.pdf",s));
 }
}
