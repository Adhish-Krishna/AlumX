package psgtech.cse.linkedindataextractor.processor.job;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.processor.service.LinkedInProcessorService;
import psgtech.cse.linkedindataextractor.worker.service.OutboxPublisher;

/**
 * Consumes at most one LinkedIn profile job at a time from Redis Streams so
 * outbound scraping stays strictly serialized on the single backend IP.
 */
@Component
public class ProfileJobConsumer {

    public static final String GROUP = "linkedin-processors";

    private final StringRedisTemplate redis;
    private final LinkedInProcessorService processorService;
    private final String consumerName = UUID.randomUUID().toString();

    public ProfileJobConsumer(StringRedisTemplate redis, LinkedInProcessorService processorService) {
        this.redis = redis;
        this.processorService = processorService;
    }

    @Scheduled(fixedDelayString = "${processor.poll-ms:1000}")
    public void poll() {
        StreamOperations<String, Object, Object> ops = redis.opsForStream();
        try {
            ops.createGroup(OutboxPublisher.STREAM, ReadOffset.from("0-0"), GROUP);
        } catch (org.springframework.data.redis.RedisSystemException
                 | org.springframework.data.redis.RedisConnectionFailureException ignored) {
            // Group already exists or Redis temporarily unavailable.
        }

        List<MapRecord<String, Object, Object>> records = ops.read(
                Consumer.from(GROUP, consumerName),
                StreamReadOptions.empty().count(1).block(Duration.ofMillis(100)),
                StreamOffset.create(OutboxPublisher.STREAM, ReadOffset.lastConsumed()));

        if (records == null || records.isEmpty()) {
            return;
        }
        for (MapRecord<String, Object, Object> record : records) {
            Object rawUsername = record.getValue().get("username");
            if (rawUsername != null) {
                processorService.processJob(rawUsername.toString());
            }
            ops.acknowledge(OutboxPublisher.STREAM, GROUP, record.getId());
        }
    }
}
