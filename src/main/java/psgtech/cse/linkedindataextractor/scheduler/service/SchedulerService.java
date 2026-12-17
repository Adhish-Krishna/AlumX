package psgtech.cse.linkedindataextractor.scheduler.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;

/**
 * Paces SCHEDULED alumni records using the dynamic inter-request interval and enforces
 * global single-record serialization across all LinkedIn accounts.
 */
@Service
public class SchedulerService {

    static final long SCHEDULER_LOCK_ID = 825491037L;
    private static final Set<AlumniStatus> IN_FLIGHT_STATUSES =
            EnumSet.of(AlumniStatus.PENDING, AlumniStatus.PROCESSING);

    private final AlumniRepository alumniRepository;
    private final SettingsCacheService settingsCacheService;
    private final Clock clock;

    public SchedulerService(
            AlumniRepository alumniRepository,
            SettingsCacheService settingsCacheService,
            Clock clock) {
        this.alumniRepository = alumniRepository;
        this.settingsCacheService = settingsCacheService;
        this.clock = clock;
    }

    /**
     * Assigns timestamps to unscheduled records, staggers colliding scheduled timestamps,
     * and releases at most one due record to PENDING when no other record is in flight.
     */
    @Transactional
    public SchedulerRunResult scheduleAndReleaseDue() {
        if (!Boolean.TRUE.equals(alumniRepository.tryAcquireSchedulerLock(SCHEDULER_LOCK_ID))) {
            return new SchedulerRunResult(0, 0, Optional.empty());
        }

        List<Alumni> scheduledRecords = alumniRepository.findScheduledForUpdate();
        if (scheduledRecords.isEmpty()) {
            return new SchedulerRunResult(0, 0, Optional.empty());
        }

        Instant now = Instant.now(clock);
        Duration interval = Duration.ofSeconds(settingsCacheService.getInterRequestIntervalSeconds());

        int assignedCount = 0;
        int staggeredCount = 0;
        Instant lastAssignedSlot = null;

        for (Alumni record : scheduledRecords) {
            Instant current = record.getScheduled();
            if (current != null) {
                if (lastAssignedSlot != null) {
                    Instant minAllowed = lastAssignedSlot.plus(interval);
                    if (current.isBefore(minAllowed)) {
                        record.setScheduled(minAllowed);
                        current = minAllowed;
                        staggeredCount++;
                    }
                }
                lastAssignedSlot = current;
            } else {
                Instant slot;
                if (lastAssignedSlot == null) {
                    slot = now;
                } else {
                    Instant minAfterLast = lastAssignedSlot.plus(interval);
                    Instant minAfterNow = lastAssignedSlot.isBefore(now) ? now.plus(interval) : minAfterLast;
                    slot = minAfterLast.isAfter(minAfterNow) ? minAfterLast : minAfterNow;
                }
                record.setScheduled(slot);
                lastAssignedSlot = slot;
                assignedCount++;
            }
        }

        if (alumniRepository.existsByStatusIn(IN_FLIGHT_STATUSES)) {
            return new SchedulerRunResult(assignedCount, staggeredCount, Optional.empty());
        }

        Alumni earliest = scheduledRecords.getFirst();
        if (earliest.getScheduled() != null && !earliest.getScheduled().isAfter(now)) {
            earliest.setStatus(AlumniStatus.PENDING);
            return new SchedulerRunResult(assignedCount, staggeredCount, Optional.of(earliest.getUrl()));
        }

        return new SchedulerRunResult(assignedCount, staggeredCount, Optional.empty());
    }

    public record SchedulerRunResult(int assignedCount, int staggeredCount, Optional<String> releasedUrl) {
    }
}
