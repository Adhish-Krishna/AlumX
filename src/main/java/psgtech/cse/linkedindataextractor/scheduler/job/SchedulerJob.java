package psgtech.cse.linkedindataextractor.scheduler.job;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.scheduler.service.SchedulerService;

/**
 * Periodically invokes {@link SchedulerService} to pace SCHEDULED alumni and release due records.
 */
@Component
public class SchedulerJob {

    private final SchedulerService schedulerService;

    public SchedulerJob(SchedulerService schedulerService) {
        this.schedulerService = schedulerService;
    }

    @Scheduled(fixedDelayString = "${scheduler.poll-ms:1000}")
    public void tick() {
        schedulerService.scheduleAndReleaseDue();
    }
}
