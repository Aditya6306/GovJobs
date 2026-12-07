package in.govjobs.portal.ingestion;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.regex.*;
final class DeadlineParser {
 private static final Pattern DATE=Pattern.compile("(?<![0-9])([0-9]{1,2})[./-]([0-9]{1,2})[./-]([0-9]{4})(?![0-9])");
 static Optional<LocalDate> parse(String text){
  // Only unambiguous, standalone dates. Leave descriptive or multiple dates for review.
  var m=DATE.matcher(text.strip());
  if(!m.matches())return Optional.empty();
  try{return Optional.of(LocalDate.of(Integer.parseInt(m.group(3)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1))));}
  catch(DateTimeException e){return Optional.empty();}
 }
}
