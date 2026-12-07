package in.govjobs.portal.ingestion;
import java.util.List;
import java.util.Set;
public final class OfficialSources {
 private OfficialSources(){}
 public record Source(String name,String url,Set<String> hosts){}
 public static final List<Source> ALL=List.of(
  new Source("UPSC examinations","https://www.upsc.gov.in/exam-notification/",Set.of("www.upsc.gov.in","upsc.gov.in","cms.upsc.gov.in","upsconline.nic.in")),
  new Source("UPSC recruitment","https://www.upsc.gov.in/advertisements/",Set.of("www.upsc.gov.in","upsc.gov.in","cms.upsc.gov.in","upsconline.nic.in")),
  new Source("UPSC updates","https://www.upsc.gov.in/home/",Set.of("www.upsc.gov.in","upsc.gov.in","cms.upsc.gov.in","upsconline.nic.in")),
  new Source("SSC notice board","https://ssc.gov.in/home/notice-board",Set.of("ssc.gov.in")),
  new Source("IBPS updates","https://www.ibps.in/index.php/crp-updates/",Set.of("www.ibps.in","ibps.in"))
 );
}
