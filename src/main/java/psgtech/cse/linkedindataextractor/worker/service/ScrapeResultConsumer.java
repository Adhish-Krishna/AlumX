package psgtech.cse.linkedindataextractor.worker.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.worker.dto.ScrapeResult;

@Component
public class ScrapeResultConsumer {
    public static final String STREAM = "linkedin:profile-results";
    private static final TypeReference<List<ScrapeResult.CompanyResult>> POSITIONS_TYPE = new TypeReference<>() {};
    private final StringRedisTemplate redis;
    private final ScrapeResultService resultService;
    private final ObjectMapper objectMapper;
    private final String consumerName = java.util.UUID.randomUUID().toString();

    public ScrapeResultConsumer(StringRedisTemplate redis, ScrapeResultService resultService, ObjectMapper objectMapper) {
        this.redis = redis;
        this.resultService = resultService;
        this.objectMapper = objectMapper;
    }

    @Scheduled(fixedDelayString = "${worker.result-poll-ms:1000}")
    public void poll() {
        StreamOperations<String, Object, Object> ops = redis.opsForStream();
        try { ops.createGroup(STREAM, ReadOffset.from("0-0"), "linkedin-workers"); }
        catch (org.springframework.data.redis.RedisSystemException | org.springframework.data.redis.RedisConnectionFailureException ignored) { }
        List<MapRecord<String, Object, Object>> records = ops.read(Consumer.from("linkedin-workers", consumerName),
                org.springframework.data.redis.connection.stream.StreamReadOptions.empty().count(20).block(Duration.ofMillis(100)),
                StreamOffset.create(STREAM, ReadOffset.lastConsumed()));
        if (records == null) return;
        for (MapRecord<String, Object, Object> record : records) {
            try {
                Object raw = record.getValue().get("username");
                Object rawPositions = record.getValue().get("positions");
                List<ScrapeResult.CompanyResult> positions = rawPositions == null || rawPositions.toString().isBlank()
                        ? List.of()
                        : objectMapper.readValue(rawPositions.toString(), POSITIONS_TYPE);
                ScrapeResult result = new ScrapeResult(raw.toString(), Boolean.parseBoolean(record.getValue().get("success").toString()),
                        (String) record.getValue().get("error"), (String) record.getValue().get("name"),
                        (String) record.getValue().get("profilePic"), (String) record.getValue().get("education"),
                        record.getValue().get("year") == null ? null : Integer.valueOf(record.getValue().get("year").toString()),
                        record.getValue().get("filterMatched") == null ? null : Boolean.valueOf(record.getValue().get("filterMatched").toString()),
                        positions);
                resultService.apply(result);
                ops.acknowledge(STREAM, "linkedin-workers", record.getId());
            } catch (Exception ignored) {
                // Malformed events remain pending for operator inspection and are never acknowledged.
            }
        }
    }
}
