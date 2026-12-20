package psgtech.cse.linkedindataextractor.api.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class LeaseExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(LeaseExpiryJob.class);
    private final WorkerService workerService;

    public LeaseExpiryJob(WorkerService workerService) {
        this.workerService = workerService;
    }

    @Scheduled(fixedDelay = 60_000)
    public void releaseExpired() {
        int released = workerService.releaseExpiredLeases();
        if (released > 0) {
            log.info("Released {} expired profile lease(s) back to SCHEDULED", released);
        }
    }
}
