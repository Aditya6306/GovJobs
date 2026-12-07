package in.govjobs.portal.notices;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
public record Notice(UUID id,String sourceName,String sourceUrl,String title,String kind,JsonNode details,Instant createdAt,Instant publishedAt) {}
