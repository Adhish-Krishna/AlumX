package psgtech.cse.linkedindataextractor.scheduler.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;
import psgtech.cse.linkedindataextractor.scheduler.service.SchedulerService.SchedulerRunResult;

@ExtendWith(MockitoExtension.class)
class SchedulerServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-17T06:00:00Z");

    @Mock
    private AlumniRepository alumniRepository;

    @Mock
    private SettingsCacheService settingsCacheService;

    private SchedulerService schedulerService;

    @BeforeEach
    void setUp() {
        schedulerService = new SchedulerService(
                alumniRepository,
                settingsCacheService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void assignsNullScheduledTimestampsWithIntervalAndReleasesOnlyFirstDueRecord() {
        Alumni first = new Alumni("alice", AlumniStatus.SCHEDULED, null);
        Alumni second = new Alumni("bob", AlumniStatus.SCHEDULED, null);
        Alumni third = new Alumni("charlie", AlumniStatus.SCHEDULED, null);

        when(alumniRepository.tryAcquireSchedulerLock(anyLong())).thenReturn(true);
        when(alumniRepository.findScheduledForUpdate()).thenReturn(List.of(first, second, third));
        when(settingsCacheService.getInterRequestIntervalSeconds()).thenReturn(30);
        when(alumniRepository.existsByStatusIn(anyCollection())).thenReturn(false);

        SchedulerRunResult result = schedulerService.scheduleAndReleaseDue();

        assertThat(result.assignedCount()).isEqualTo(3);
        assertThat(result.staggeredCount()).isZero();
        assertThat(result.releasedUrl()).contains("alice");

        assertThat(first.getScheduled()).isEqualTo(NOW);
        assertThat(first.getStatus()).isEqualTo(AlumniStatus.PENDING);

        assertThat(second.getScheduled()).isEqualTo(NOW.plusSeconds(30));
        assertThat(second.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);

        assertThat(third.getScheduled()).isEqualTo(NOW.plusSeconds(60));
        assertThat(third.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
    }

    @Test
    void staggersCollidingScheduledTimestampsByDynamicInterval() {
        Instant target = NOW.plusSeconds(120);
        Alumni first = new Alumni("alice", AlumniStatus.SCHEDULED, target);
        Alumni second = new Alumni("bob", AlumniStatus.SCHEDULED, target);
        Alumni third = new Alumni("charlie", AlumniStatus.SCHEDULED, target.plusSeconds(10));

        when(alumniRepository.tryAcquireSchedulerLock(anyLong())).thenReturn(true);
        when(alumniRepository.findScheduledForUpdate()).thenReturn(List.of(first, second, third));
        when(settingsCacheService.getInterRequestIntervalSeconds()).thenReturn(45);
        when(alumniRepository.existsByStatusIn(anyCollection())).thenReturn(false);

        SchedulerRunResult result = schedulerService.scheduleAndReleaseDue();

        assertThat(result.assignedCount()).isZero();
        assertThat(result.staggeredCount()).isEqualTo(2);
        assertThat(result.releasedUrl()).isEmpty();

        assertThat(first.getScheduled()).isEqualTo(target);
        assertThat(second.getScheduled()).isEqualTo(target.plusSeconds(45));
        assertThat(third.getScheduled()).isEqualTo(target.plusSeconds(90));
        assertThat(first.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
    }

    @Test
    void doesNotReleaseAnyRecordWhenAnotherRecordIsPendingOrProcessing() {
        Alumni first = new Alumni("alice", AlumniStatus.SCHEDULED, NOW.minusSeconds(10));
        Alumni second = new Alumni("bob", AlumniStatus.SCHEDULED, null);

        when(alumniRepository.tryAcquireSchedulerLock(anyLong())).thenReturn(true);
        when(alumniRepository.findScheduledForUpdate()).thenReturn(List.of(first, second));
        when(settingsCacheService.getInterRequestIntervalSeconds()).thenReturn(30);
        when(alumniRepository.existsByStatusIn(anyCollection())).thenReturn(true);

        SchedulerRunResult result = schedulerService.scheduleAndReleaseDue();

        assertThat(result.assignedCount()).isEqualTo(1);
        assertThat(result.releasedUrl()).isEmpty();
        assertThat(first.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(second.getScheduled()).isEqualTo(NOW.plusSeconds(30));
        assertThat(second.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
    }

    @Test
    void skipsExecutionWhenAdvisoryLockIsHeldElsewhere() {
        when(alumniRepository.tryAcquireSchedulerLock(anyLong())).thenReturn(false);

        SchedulerRunResult result = schedulerService.scheduleAndReleaseDue();

        assertThat(result).isEqualTo(new SchedulerRunResult(0, 0, java.util.Optional.empty()));
        verify(alumniRepository, never()).findScheduledForUpdate();
    }
}
