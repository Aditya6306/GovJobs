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
  new Source("SBI current openings","https://sbi.bank.in/web/careers/current-openings",Set.of("sbi.bank.in","www.sbi.bank.in","sbi.co.in","www.sbi.co.in","ibpsreg.ibps.in","recruitment.sbi.bank.in")),
  new Source("MANIT non-teaching recruitment","https://www.manit.ac.in/content/non-teaching-recruitment-2026",Set.of("www.manit.ac.in","manit.ac.in","ibpsreg.ibps.in")),
  new Source("IBPS updates","https://www.ibps.in/index.php/crp-updates/",Set.of("www.ibps.in","ibps.in","ibpsreg.ibps.in")),
  new Source("IBPS recruitment","https://www.ibps.in/index.php/recruitment/",Set.of("www.ibps.in","ibps.in","ibpsreg.ibps.in")),
  new Source("ISRO opportunities","https://www.isro.gov.in/CurrentOpportunities.html",Set.of("www.isro.gov.in","isro.gov.in","new1.isro.gov.in")),
  new Source("NTA careers","https://www.eoi.nta.gov.in/careers/",Set.of("www.eoi.nta.gov.in","eoi.nta.gov.in"))
 );
}
