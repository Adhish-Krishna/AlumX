package psgtech.cse.linkedindataextractor.processor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.FallbackChain;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;
import psgtech.cse.linkedindataextractor.core.domain.Notification;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;
import psgtech.cse.linkedindataextractor.core.domain.Routing;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.FallbackChainRepository;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.NotificationRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.RoutingRepository;
import psgtech.cse.linkedindataextractor.core.security.AesGcmCryptoService;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInBlockedException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInRateLimitedException;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;
import psgtech.cse.linkedindataextractor.processor.ratelimit.IstRateLimitService;
import psgtech.cse.linkedindataextractor.processor.service.LinkedInProcessorService.ProcessOutcome;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerProfileFetcher;

@ExtendWith(MockitoExtension.class)
class LinkedInProcessorServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-14T09:30:00Z");

    @Mock private RoutingRepository routingRepository;
    @Mock private FallbackChainRepository fallbackChainRepository;
    @Mock private LinkedInAccountRepository accountRepository;
    @Mock private NotificationRepository notificationRepository;
    @Mock private AlumniRepository alumniRepository;
    @Mock private OutboxEventRepository outboxEventRepository;
    @Mock private AesGcmCryptoService cryptoService;
    @Mock private IstRateLimitService rateLimitService;
    @Mock private SettingsCacheService settingsCacheService;
    @Mock private VoyagerProfileFetcher profileFetcher;
    @Mock private StringRedisTemplate redis;
    @Mock private StreamOperations<String, Object, Object> streamOps;

    private LinkedInProcessorService service;

    @BeforeEach
    void setUp() {
        service = new LinkedInProcessorService(
                routingRepository, fallbackChainRepository, accountRepository, notificationRepository,
                alumniRepository, outboxEventRepository,
                cryptoService, rateLimitService, settingsCacheService, profileFetcher,
                redis, new ObjectMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void blocksFirstAccountImmediatelyOn999AndFailsOverToSecondAccount() {
        Routing routing = new Routing("default");
        LinkedInAccount acc1 = new LinkedInAccount(UUID.randomUUID(), "acc1", "c1", "u1", 30, RateLimitInterval.DAY);
        LinkedInAccount acc2 = new LinkedInAccount(UUID.randomUUID(), "acc2", "c2", "u2", 30, RateLimitInterval.DAY);

        when(routingRepository.findAll()).thenReturn(List.of(routing));
        when(fallbackChainRepository.findByRoutingIdOrderByPositionAsc(routing.getId()))
                .thenReturn(List.of(new FallbackChain(acc1, routing, 0), new FallbackChain(acc2, routing, 1)));
        when(rateLimitService.tryConsume(any(), eq(30), eq(RateLimitInterval.DAY))).thenReturn(true);

        when(cryptoService.decrypt("c1", "linked_in_accounts:" + acc1.getId() + ":cookie"))
                .thenReturn("li_at=1; JSESSIONID=\"ajax:1\"");
        when(cryptoService.decrypt("u1", "linked_in_accounts:" + acc1.getId() + ":user_agent")).thenReturn("UA1");
        when(cryptoService.decrypt("c2", "linked_in_accounts:" + acc2.getId() + ":cookie"))
                .thenReturn("li_at=2; JSESSIONID=\"ajax:2\"");
        when(cryptoService.decrypt("u2", "linked_in_accounts:" + acc2.getId() + ":user_agent")).thenReturn("UA2");

        when(profileFetcher.fetch(eq("ada"), any()))
                .thenThrow(new LinkedInBlockedException("999"))
                .thenReturn(new ExtractedProfile(
                        "ada", "urn:1", "Ada Lovelace", "https://media.licdn.com/pic.jpg",
                        "B.E. CSE", 2024, null,
                        List.of(new ExtractedPosition("Acme", null, "Engineer", true)),
                        List.of()));
        when(redis.opsForStream()).thenReturn(streamOps);

        ProcessOutcome outcome = service.processJob("ada");

        assertThat(outcome).isEqualTo(ProcessOutcome.SUCCEEDED);
        assertThat(acc1.isBlocked()).isTrue();
        assertThat(acc1.getBlockedReason()).isEqualTo("LINKEDIN_BLOCKED_999");
        assertThat(acc2.isBlocked()).isFalse();
        verify(notificationRepository).save(any(Notification.class));
        verify(streamOps).add(any());
    }

    @Test
    void marksProfileFailedWhenSingleAccountGetsSessionRejected() {
        Routing routing = new Routing("default");
        LinkedInAccount acc1 = new LinkedInAccount(UUID.randomUUID(), "acc1", "c1", "u1", 30, RateLimitInterval.DAY);
        Alumni alumni = new Alumni("ada", AlumniStatus.PROCESSING, null);

        when(routingRepository.findAll()).thenReturn(List.of(routing));
        when(fallbackChainRepository.findByRoutingIdOrderByPositionAsc(routing.getId()))
                .thenReturn(List.of(new FallbackChain(acc1, routing, 0)));
        when(rateLimitService.tryConsume(acc1.getId(), 30, RateLimitInterval.DAY)).thenReturn(true);
        when(cryptoService.decrypt("c1", "linked_in_accounts:" + acc1.getId() + ":cookie"))
                .thenReturn("li_at=1; JSESSIONID=\"ajax:1\"");
        when(cryptoService.decrypt("u1", "linked_in_accounts:" + acc1.getId() + ":user_agent")).thenReturn("UA1");
        when(profileFetcher.fetch(eq("ada"), any())).thenThrow(new SessionRejectedException("302"));
        when(alumniRepository.findById("ada")).thenReturn(Optional.of(alumni));

        ProcessOutcome outcome = service.processJob("ada");

        assertThat(outcome).isEqualTo(ProcessOutcome.FAILED);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.FAILED);
        assertThat(alumni.getError()).isEqualTo("SESSION_REJECTED");
        assertThat(acc1.isBlocked()).isTrue();
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    void reschedulesToEarliestNonBlockedResetWhenRateLimitedAndNeverBlocksAccount() {
        Routing routing = new Routing("default");
        LinkedInAccount blockedAcc = new LinkedInAccount(UUID.randomUUID(), "blocked", "c0", "u0", 10, RateLimitInterval.MINUTE);
        blockedAcc.setBlocked(true);
        blockedAcc.setBlockedReason("LINKEDIN_BLOCKED_999");

        LinkedInAccount rateLimitedAcc = new LinkedInAccount(UUID.randomUUID(), "acc1", "c1", "u1", 30, RateLimitInterval.DAY);
        Alumni alumni = new Alumni("ada", AlumniStatus.PROCESSING, null);
        Instant dayReset = Instant.parse("2026-11-14T18:30:00Z");

        when(routingRepository.findAll()).thenReturn(List.of(routing));
        when(fallbackChainRepository.findByRoutingIdOrderByPositionAsc(routing.getId()))
                .thenReturn(List.of(new FallbackChain(blockedAcc, routing, 0), new FallbackChain(rateLimitedAcc, routing, 1)));
        when(rateLimitService.tryConsume(rateLimitedAcc.getId(), 30, RateLimitInterval.DAY)).thenReturn(true);
        when(cryptoService.decrypt("c1", "linked_in_accounts:" + rateLimitedAcc.getId() + ":cookie"))
                .thenReturn("li_at=1; JSESSIONID=\"ajax:1\"");
        when(cryptoService.decrypt("u1", "linked_in_accounts:" + rateLimitedAcc.getId() + ":user_agent")).thenReturn("UA1");
        when(profileFetcher.fetch(eq("ada"), any())).thenThrow(new LinkedInRateLimitedException("429"));

        when(alumniRepository.findById("ada")).thenReturn(Optional.of(alumni));
        when(settingsCacheService.getInterRequestIntervalSeconds()).thenReturn(30);
        when(rateLimitService.nextResetTime(RateLimitInterval.DAY)).thenReturn(dayReset);
        when(alumniRepository.findMaxScheduledByStatus(AlumniStatus.SCHEDULED))
                .thenReturn(Optional.of(dayReset));
        when(outboxEventRepository.existsByAggregateIdAndStatus("ada", OutboxStatus.PENDING)).thenReturn(false);

        ProcessOutcome outcome = service.processJob("ada");

        assertThat(outcome).isEqualTo(ProcessOutcome.RESCHEDULED);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(alumni.getScheduled()).isEqualTo(dayReset.plusSeconds(30));
        assertThat(alumni.getError()).isEqualTo("RATE_LIMIT_EXHAUSTED");
        assertThat(rateLimitedAcc.isBlocked()).isFalse();
        verify(notificationRepository, never()).save(any());
        verify(rateLimitService, never()).nextResetTime(RateLimitInterval.MINUTE);
    }

    @Test
    void skipsAlreadyBlockedAccountsAndMarksProfileFailed() {
        Routing routing = new Routing("default");
        LinkedInAccount acc1 = new LinkedInAccount(UUID.randomUUID(), "acc1", "c1", "u1", 30, RateLimitInterval.DAY);
        acc1.setBlocked(true);
        acc1.setBlockedReason("LINKEDIN_BLOCKED_999");
        Alumni alumni = new Alumni("ada", AlumniStatus.PROCESSING, null);

        when(routingRepository.findAll()).thenReturn(List.of(routing));
        when(fallbackChainRepository.findByRoutingIdOrderByPositionAsc(routing.getId()))
                .thenReturn(List.of(new FallbackChain(acc1, routing, 0)));
        when(alumniRepository.findById("ada")).thenReturn(Optional.of(alumni));

        ProcessOutcome outcome = service.processJob("ada");

        assertThat(outcome).isEqualTo(ProcessOutcome.FAILED);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.FAILED);
        assertThat(alumni.getError()).isEqualTo("LINKEDIN_BLOCKED_999");
        verify(profileFetcher, never()).fetch(any(), any());
    }
}
