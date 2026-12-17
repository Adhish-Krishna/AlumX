package psgtech.cse.linkedindataextractor.worker.job;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.worker.service.OutboxPublisher;

/**
 * Periodically polls PENDING outbox events and publishes them to Redis Streams.
 */
@Component
public class OutboxPollerJob {

    private final OutboxPublisher outboxPublisher;
    private final int batchSize;

    public OutboxPollerJob(
            OutboxPublisher outboxPublisher,
            @Value("${worker.outbox-batch-size:20}") int batchSize) {
        this.outboxPublisher = outboxPublisher;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${worker.outbox-poll-ms:1000}")
    public void poll() {
        outboxPublisher.publishPending(batchSize);
    }
}
