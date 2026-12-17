package psgtech.cse.linkedindataextractor.worker.service;

import java.time.Instant;
import java.util.List;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.OutboxEvent;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;

@Service
public class OutboxPublisher {
    public static final String STREAM = "linkedin:profile-jobs";
    private final OutboxEventRepository outbox;
    private final AlumniRepository alumni;
    private final StringRedisTemplate redis;

    public OutboxPublisher(OutboxEventRepository outbox, AlumniRepository alumni, StringRedisTemplate redis) {
        this.outbox = outbox;
        this.alumni = alumni;
        this.redis = redis;
    }

    @Transactional
    public int publishPending(int batchSize) {
        if (batchSize < 1 || batchSize > 500) throw new IllegalArgumentException("batchSize must be 1..500");
        List<OutboxEvent> events = outbox.lockPending(batchSize);
        int published = 0;
        for (OutboxEvent event : events) {
            Alumni profile = alumni.findById(event.getAggregateId()).orElse(null);
            if (profile == null || profile.getStatus() != AlumniStatus.PENDING) continue;
            MapRecord<String, String, String> record = StreamRecords.mapBacked(
                    java.util.Map.of("eventId", event.getId().toString(), "username", profile.getUrl(), "profileUrl", profile.getFullLinkedInUrl(), "eventType", event.getEventType()))
                    .withStreamKey(STREAM);
            redis.opsForStream().add(record);
            profile.setStatus(AlumniStatus.PROCESSING);
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(Instant.now());
            published++;
        }
        return published;
    }
}
