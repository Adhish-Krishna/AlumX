package psgtech.cse.linkedindataextractor.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.scheduler.service.SchedulerService;
import psgtech.cse.linkedindataextractor.scheduler.service.SchedulerService.SchedulerRunResult;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.task.scheduling.enabled=false",
        "spring.datasource.url=jdbc:postgresql://localhost:5432/postgres?sslmode=disable",
        "spring.datasource.username=postgres",
        "spring.datasource.password=local_test_only",
        "spring.data.redis.url=redis://localhost:6379",
        "app.security.aes-master-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
        "app.security.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
class SchedulerIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SchedulerService schedulerService;

    @Test
    void staggersCollisionsAssignsNullsAndReleasesOnlyOnePendingAtATime() {
        String prefix = "sched-it-" + UUID.randomUUID().toString().substring(0, 8);
        String u1 = prefix + "-1";
        String u2 = prefix + "-2";
        String u3 = prefix + "-3";
        Instant dueNow = Instant.parse("2000-01-01T00:00:00Z");

        Integer inFlightBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM alumni WHERE status IN ('PENDING', 'PROCESSING')", Integer.class);
        boolean canRelease = inFlightBefore != null && inFlightBefore == 0;

        try {
            jdbc.update("INSERT INTO alumni(url, status, scheduled) VALUES (?, 'SCHEDULED', ?)",
                    u1, Timestamp.from(dueNow));
            jdbc.update("INSERT INTO alumni(url, status, scheduled) VALUES (?, 'SCHEDULED', ?)",
                    u2, Timestamp.from(dueNow));
            jdbc.update("INSERT INTO alumni(url, status, scheduled) VALUES (?, 'SCHEDULED', NULL)", u3);

            SchedulerRunResult firstRun = schedulerService.scheduleAndReleaseDue();
            assertThat(firstRun.assignedCount()).isEqualTo(1);
            assertThat(firstRun.staggeredCount()).isEqualTo(1);
            if (canRelease) {
                assertThat(firstRun.releasedUrl()).contains(u1);
                assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url = ?", String.class, u1))
                        .isEqualTo(AlumniStatus.PENDING.name());
            } else {
                assertThat(firstRun.releasedUrl()).isEmpty();
            }
            assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url = ?", String.class, u2))
                    .isEqualTo(AlumniStatus.SCHEDULED.name());
            assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url = ?", String.class, u3))
                    .isEqualTo(AlumniStatus.SCHEDULED.name());

            Timestamp u2Scheduled = jdbc.queryForObject(
                    "SELECT scheduled FROM alumni WHERE url = ?", Timestamp.class, u2);
            Timestamp u3Scheduled = jdbc.queryForObject(
                    "SELECT scheduled FROM alumni WHERE url = ?", Timestamp.class, u3);
            assertThat(u2Scheduled.toInstant()).isEqualTo(dueNow.plusSeconds(30));
            assertThat(u3Scheduled.toInstant()).isAfter(u2Scheduled.toInstant());

            // Even if u2 is forced overdue while u1 is still PENDING, scheduler must not release u2.
            jdbc.update("UPDATE alumni SET scheduled = ? WHERE url = ?", Timestamp.from(dueNow), u2);
            SchedulerRunResult secondRun = schedulerService.scheduleAndReleaseDue();
            assertThat(secondRun.releasedUrl()).isEmpty();
            assertThat(jdbc.queryForObject("SELECT status FROM alumni WHERE url = ?", String.class, u2))
                    .isEqualTo(AlumniStatus.SCHEDULED.name());
        } finally {
            jdbc.update("DELETE FROM alumni WHERE url IN (?, ?, ?)", u1, u2, u3);
        }
    }
}
