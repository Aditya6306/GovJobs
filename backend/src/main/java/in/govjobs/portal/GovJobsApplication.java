package in.govjobs.portal;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication
@EnableScheduling
public class GovJobsApplication {
 public static void main(String[] args) { SpringApplication.run(GovJobsApplication.class,args); }
}
