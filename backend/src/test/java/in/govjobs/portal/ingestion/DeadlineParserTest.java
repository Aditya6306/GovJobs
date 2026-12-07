package in.govjobs.portal.ingestion;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DeadlineParserTest{
 @Test void parsesIndianDates(){assertEquals("2027-01-31",DeadlineParser.parse("31/01/2027").orElseThrow().toString());}
 @Test void rejectsAmbiguousOrInvalidDates(){assertTrue(DeadlineParser.parse("31/02/2027").isEmpty());assertTrue(DeadlineParser.parse("From 1/1/2027 to 31/1/2027").isEmpty());}
}
