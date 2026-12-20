package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.RegisterWorkerRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitEducationPayload;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitPositionPayload;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitResultRequest;
import psgtech.cse.linkedindataextractor.api.security.TokenHashUtil;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Company;
import psgtech.cse.linkedindataextractor.core.domain.ProfileLease;
import psgtech.cse.linkedindataextractor.core.domain.Worker;
import psgtech.cse.linkedindataextractor.core.domain.WorkerDailyUsage;
import psgtech.cse.linkedindataextractor.core.domain.WorkerInvite;
import psgtech.cse.linkedindataextractor.core.domain.WorkerStatus;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.CompanyRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;
import psgtech.cse.linkedindataextractor.core.repository.ProfileLeaseRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerDailyUsageRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerInviteRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerRepository;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;

@ExtendWith(MockitoExtension.class)
class WorkerServiceTest {

    @Mock private WorkerRepository workerRepository;
    @Mock private WorkerInviteRepository inviteRepository;
    @Mock private WorkerDailyUsageRepository dailyUsageRepository;
    @Mock private ProfileLeaseRepository leaseRepository;
    @Mock private AlumniRepository alumniRepository;
    @Mock private CompanyRepository companyRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private SettingsCacheService settingsCache;

    private final Instant now = Instant.parse("2026-12-20T07:00:00Z");
    private WorkerService service;

    @BeforeEach
    void setUp() {
        service = new WorkerService(
                workerRepository, inviteRepository, dailyUsageRepository, leaseRepository,
                alumniRepository, companyRepository, positionRepository,
                settingsCache, Clock.fixed(now, ZoneOffset.UTC), 120, 48);
    }

    @Test
    void registerConsumesInviteAndIssuesWorkerToken() {
        String code = "invite-123";
        WorkerInvite invite = new WorkerInvite(
                UUID.randomUUID(), "Student Laptop", TokenHashUtil.sha256Hex(code), now.plusSeconds(3600), now);
        when(inviteRepository.findByCodeHash(TokenHashUtil.sha256Hex(code))).thenReturn(Optional.of(invite));

        var res = service.register(new RegisterWorkerRequest(code, "Arun's Chrome"), "10.0.0.5");

        assertThat(res.name()).isEqualTo("Student Laptop");
        assertThat(res.token()).isNotBlank();
        assertThat(invite.getUsedAt()).isEqualTo(now);
        verify(workerRepository).save(any(Worker.class));
    }

    @Test
    void leaseSkipsJobWhenAnotherWorkerUsedSameIpWithinCooldown() {
        String token = "tok-abc";
        Worker worker = new Worker(UUID.randomUUID(), "W1", TokenHashUtil.sha256Hex(token), now);
        when(workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(token))).thenReturn(Optional.of(worker));
        when(settingsCache.getWorkerDailyLimit()).thenReturn(30);
        when(settingsCache.getWorkerSameIpCooldownSeconds()).thenReturn(10);
        when(dailyUsageRepository.findById(any())).thenReturn(Optional.empty());
        when(workerRepository.existsByLastIpAndLastSeenAtAfterAndIdNot(eq("203.0.113.1"), any(), eq(worker.getId())))
                .thenReturn(true);

        var outcome = service.leaseNext("Bearer " + token, "203.0.113.1");

        assertThat(outcome.job()).isNull();
        assertThat(outcome.dailyLimitReached()).isFalse();
    }

    @Test
    void leaseBlocksWhenWorkerReachedDailyLimitInIst() {
        String token = "tok-lim";
        Worker worker = new Worker(UUID.randomUUID(), "W1", TokenHashUtil.sha256Hex(token), now);
        LocalDate istDate = LocalDate.of(2026, 12, 20);
        WorkerDailyUsage usage = new WorkerDailyUsage(worker.getId(), istDate, 30);

        when(workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(token))).thenReturn(Optional.of(worker));
        when(settingsCache.getWorkerDailyLimit()).thenReturn(30);
        when(dailyUsageRepository.findById(new WorkerDailyUsage.Key(worker.getId(), istDate)))
                .thenReturn(Optional.of(usage));

        var outcome = service.leaseNext("Bearer " + token, "203.0.113.9");

        assertThat(outcome.job()).isNull();
        assertThat(outcome.dailyLimitReached()).isTrue();
    }

    @Test
    void submitFinishedAppliesServerSideFilterAndSavesCompanyPositions() {
        String token = "tok-ok";
        Worker worker = new Worker(UUID.randomUUID(), "W1", TokenHashUtil.sha256Hex(token), now);
        Alumni alumni = new Alumni("john-doe", AlumniStatus.PROCESSING, null);
        ProfileLease lease = new ProfileLease("john-doe", worker, now, now.plusSeconds(300));

        when(workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(token))).thenReturn(Optional.of(worker));
        when(alumniRepository.findById("john-doe")).thenReturn(Optional.of(alumni));
        when(leaseRepository.findByUrlAndWorkerId("john-doe", worker.getId())).thenReturn(Optional.of(lease));
        when(settingsCache.getProfileFilter()).thenReturn(Optional.of(
                ProfileFilter.parseAndValidate("{\"logic\":\"AND\",\"conditions\":[{\"field\":\"SCHOOL\",\"operator\":\"CONTAINS\",\"value\":\"PSG\"}]}")));
        when(companyRepository.save(any(Company.class))).thenAnswer(inv -> inv.getArgument(0));

        service.submitResult("Bearer " + token, new SubmitResultRequest(
                "john-doe",
                "FINISHED",
                null,
                "John Doe",
                "https://media.licdn.com/pic.jpg",
                "B.E. - CSE, PSG College of Technology (2020-2024)",
                2024,
                List.of(new SubmitPositionPayload("Acme", "https://media.licdn.com/logo.png", "SWE", true)),
                List.of(new SubmitEducationPayload("PSG College of Technology", "B.E.", "CSE", 2020, 2024))),
                "203.0.113.2");

        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.FINISHED);
        assertThat(alumni.getFilterMatched()).isTrue();
        assertThat(alumni.getYear()).isEqualTo(2024);
        verify(leaseRepository).delete(lease);
        verify(positionRepository).deleteByAlumniUrl("john-doe");
        verify(positionRepository).save(any());
    }

    @Test
    void submitBlockedMarksWorkerBlockedAndRequeuesProfile() {
        String token = "tok-blk";
        Worker worker = new Worker(UUID.randomUUID(), "W1", TokenHashUtil.sha256Hex(token), now);
        Alumni alumni = new Alumni("john-doe", AlumniStatus.PROCESSING, null);
        ProfileLease lease = new ProfileLease("john-doe", worker, now, now.plusSeconds(300));

        when(workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(token))).thenReturn(Optional.of(worker));
        when(alumniRepository.findById("john-doe")).thenReturn(Optional.of(alumni));
        when(leaseRepository.findByUrlAndWorkerId("john-doe", worker.getId())).thenReturn(Optional.of(lease));

        service.submitResult("Bearer " + token, new SubmitResultRequest(
                "john-doe", "BLOCKED", "HTTP 999", null, null, null, null, List.of(), List.of()), "203.0.113.3");

        assertThat(worker.getStatus()).isEqualTo(WorkerStatus.BLOCKED);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        verify(leaseRepository).delete(lease);
    }

    @Test
    void disconnectMarksWorkerDisconnectedAndReleasesActiveLease() {
        String token = "tok-disc";
        Worker worker = new Worker(UUID.randomUUID(), "W1", TokenHashUtil.sha256Hex(token), now);
        Alumni alumni = new Alumni("jane-doe", AlumniStatus.PROCESSING, null);
        ProfileLease lease = new ProfileLease("jane-doe", worker, now, now.plusSeconds(300));

        when(workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(token))).thenReturn(Optional.of(worker));
        when(leaseRepository.findByWorkerIdIn(List.of(worker.getId()))).thenReturn(List.of(lease));
        when(alumniRepository.findById("jane-doe")).thenReturn(Optional.of(alumni));

        service.disconnectWorker("Bearer " + token);

        assertThat(worker.getStatus()).isEqualTo(WorkerStatus.DISCONNECTED);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        verify(leaseRepository).delete(lease);
    }

    @Test
    void overviewMarksDisconnectedAndRevokedWorkersOfflineEvenWhenRecentlySeen() {
        Worker active = new Worker(UUID.randomUUID(), "Active", "h1", now);
        active.setLastSeenAt(now.minusSeconds(10));
        Worker disconnected = new Worker(UUID.randomUUID(), "Left", "h2", now);
        disconnected.setStatus(WorkerStatus.DISCONNECTED);
        disconnected.setLastSeenAt(now.minusSeconds(5));
        Worker revoked = new Worker(UUID.randomUUID(), "Banned", "h3", now);
        revoked.setStatus(WorkerStatus.REVOKED);
        revoked.setLastSeenAt(now.minusSeconds(5));

        when(settingsCache.getWorkerDailyLimit()).thenReturn(30);
        when(workerRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(active, disconnected, revoked));
        when(leaseRepository.findByWorkerIdIn(any())).thenReturn(List.of());
        when(dailyUsageRepository.findByIdWorkerIdInAndIdUsageDate(any(), any())).thenReturn(List.of());
        when(inviteRepository.findByUsedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(any())).thenReturn(List.of());

        var overview = service.getOverview();

        assertThat(overview.workers()).hasSize(3);
        assertThat(overview.workers().get(0).online()).isTrue();
        assertThat(overview.workers().get(1).online()).isFalse();
        assertThat(overview.workers().get(2).online()).isFalse();
    }
}
