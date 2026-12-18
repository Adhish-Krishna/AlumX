package psgtech.cse.linkedindataextractor.processor.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.FallbackChain;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;
import psgtech.cse.linkedindataextractor.core.domain.Notification;
import psgtech.cse.linkedindataextractor.core.domain.OutboxEvent;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;
import psgtech.cse.linkedindataextractor.core.domain.Routing;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.FallbackChainRepository;
import psgtech.cse.linkedindataextractor.core.repository.LinkedInAccountRepository;
import psgtech.cse.linkedindataextractor.core.repository.NotificationRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.RoutingRepository;
import psgtech.cse.linkedindataextractor.core.security.AesGcmCryptoService;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInApiException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInBlockedException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInRateLimitedException;
import psgtech.cse.linkedindataextractor.processor.exception.ProfileNotFoundException;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.LinkedInSession;
import psgtech.cse.linkedindataextractor.processor.ratelimit.IstRateLimitService;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerProfileFetcher;
import psgtech.cse.linkedindataextractor.worker.dto.ScrapeResult;
import psgtech.cse.linkedindataextractor.worker.service.ScrapeResultConsumer;

/**
 * Executes a single LinkedIn scrape job sequentially across the active Fallback_chain,
 * enforcing IST rate limits, immediate failover, and staggered rescheduling on exhaustion.
 */
@Service
public class LinkedInProcessorService {

    private final RoutingRepository routingRepository;
    private final FallbackChainRepository fallbackChainRepository;
    private final LinkedInAccountRepository accountRepository;
    private final NotificationRepository notificationRepository;
    private final AlumniRepository alumniRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final AesGcmCryptoService cryptoService;
    private final IstRateLimitService rateLimitService;
    private final SettingsCacheService settingsCacheService;
    private final VoyagerProfileFetcher profileFetcher;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public LinkedInProcessorService(
            RoutingRepository routingRepository,
            FallbackChainRepository fallbackChainRepository,
            LinkedInAccountRepository accountRepository,
            NotificationRepository notificationRepository,
            AlumniRepository alumniRepository,
            OutboxEventRepository outboxEventRepository,
            AesGcmCryptoService cryptoService,
            IstRateLimitService rateLimitService,
            SettingsCacheService settingsCacheService,
            VoyagerProfileFetcher profileFetcher,
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            Clock clock) {
        this.routingRepository = routingRepository;
        this.fallbackChainRepository = fallbackChainRepository;
        this.accountRepository = accountRepository;
        this.notificationRepository = notificationRepository;
        this.alumniRepository = alumniRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.cryptoService = cryptoService;
        this.rateLimitService = rateLimitService;
        this.settingsCacheService = settingsCacheService;
        this.profileFetcher = profileFetcher;
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public ProcessOutcome processJob(String username) {
        if (username == null || username.isBlank()) {
            return ProcessOutcome.SKIPPED;
        }
        List<Routing> routings = routingRepository.findAll();
        if (routings.isEmpty()) {
            return rescheduleOrFailExhausted(username, List.of());
        }
        List<FallbackChain> chain = fallbackChainRepository.findByRoutingIdOrderByPositionAsc(routings.getFirst().getId());
        if (chain.isEmpty()) {
            return rescheduleOrFailExhausted(username, List.of());
        }

        String lastError = null;
        for (FallbackChain hop : chain) {
            LinkedInAccount account = hop.getAccount();
            if (account.isBlocked()) {
                if (lastError == null && account.getBlockedReason() != null) {
                    lastError = account.getBlockedReason();
                }
                continue;
            }
            if (rateLimitService.isAccountBlocked(account.getId())) {
                continue;
            }
            if (!rateLimitService.tryConsume(account.getId(), account.getRateLimit(), account.getInterval())) {
                continue;
            }

            try {
                LinkedInSession session = decryptSession(account);
                ExtractedProfile extracted = profileFetcher.fetch(username, session);
                if (account.getConsecutiveErrors() > 0) {
                    account.setConsecutiveErrors(0);
                    accountRepository.save(account);
                }
                publishSuccess(username, extracted);
                return ProcessOutcome.SUCCEEDED;
            } catch (LinkedInRateLimitedException ex) {
                lastError = ex.getErrorCode();
                recordAccountError(account, ex.getErrorCode());
            } catch (LinkedInBlockedException ex) {
                lastError = ex.getErrorCode();
                recordAccountError(account, ex.getErrorCode());
            } catch (SessionRejectedException ex) {
                lastError = ex.getErrorCode();
                recordAccountError(account, ex.getErrorCode());
            } catch (ProfileNotFoundException ex) {
                publishFailure(username, ex.getErrorCode());
                return ProcessOutcome.FAILED;
            } catch (LinkedInApiException ex) {
                recordAccountError(account, ex.getErrorCode());
                publishFailure(username, ex.getErrorCode());
                return ProcessOutcome.FAILED;
            }
        }

        return rescheduleOrFailExhausted(username, chain, lastError);
    }

    private void recordAccountError(LinkedInAccount account, String errorCode) {
        boolean newlyBlocked = account.recordConsecutiveError(errorCode, Instant.now(clock));
        accountRepository.save(account);
        if (newlyBlocked) {
            notificationRepository.save(new Notification(
                    UUID.randomUUID(),
                    account.getId(),
                    account.getName(),
                    "ACCOUNT_BLOCKED",
                    "Account '" + account.getName() + "' was blocked after 3 consecutive errors ("
                            + errorCode + "). Update its credentials to unblock."));
        }
    }

    private LinkedInSession decryptSession(LinkedInAccount account) {
        UUID id = account.getId();
        String cookie = cryptoService.decrypt(account.getCookie(), "linked_in_accounts:" + id + ":cookie");
        String userAgent = cryptoService.decrypt(account.getUserAgent(), "linked_in_accounts:" + id + ":user_agent");
        return LinkedInSession.fromAccount(cookie, userAgent);
    }

    private void publishSuccess(String username, ExtractedProfile profile) {
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("username", username);
        payload.put("success", "true");
        if (profile.fullName() != null) payload.put("name", profile.fullName());
        if (profile.profilePic() != null) payload.put("profilePic", profile.profilePic());
        if (profile.educationSummary() != null) payload.put("education", profile.educationSummary());
        if (profile.graduationYear() != null) payload.put("year", String.valueOf(profile.graduationYear()));
        payload.put("psgCse", String.valueOf(profile.psgCse()));

        List<ScrapeResult.CompanyResult> positions = profile.positions().stream()
                .map(p -> new ScrapeResult.CompanyResult(p.company(), p.logo(), p.title(), p.latest()))
                .toList();
        try {
            payload.put("positions", objectMapper.writeValueAsString(positions));
        } catch (JacksonException ex) {
            payload.put("positions", "[]");
        }

        MapRecord<String, String, String> record = StreamRecords.mapBacked(payload)
                .withStreamKey(ScrapeResultConsumer.STREAM);
        redis.opsForStream().add(record);
    }

    private void publishFailure(String username, String errorCode) {
        MapRecord<String, String, String> record = StreamRecords.mapBacked(Map.of(
                        "username", username,
                        "success", "false",
                        "error", errorCode))
                .withStreamKey(ScrapeResultConsumer.STREAM);
        redis.opsForStream().add(record);
    }

    private ProcessOutcome rescheduleOrFailExhausted(String username, List<FallbackChain> chain) {
        return rescheduleOrFailExhausted(username, chain, null);
    }

    private ProcessOutcome rescheduleOrFailExhausted(String username, List<FallbackChain> chain, String lastError) {
        Alumni alumni = alumniRepository.findById(username).orElse(null);
        if (alumni == null) {
            return ProcessOutcome.SKIPPED;
        }
        String resolvedError = (lastError != null && !lastError.isBlank())
                ? lastError
                : (chain.isEmpty() ? "NO_ROUTING_CHAIN" : "RATE_LIMIT_EXHAUSTED");
        int maxRetries = settingsCacheService.getMaxProfileRetries();
        if (alumni.getRetryCount() >= maxRetries) {
            alumni.setStatus(AlumniStatus.FAILED);
            alumni.setError(resolvedError);
            return ProcessOutcome.FAILED;
        }

        int intervalSeconds = settingsCacheService.getInterRequestIntervalSeconds();
        Instant now = Instant.now(clock);
        Instant earliestReset = chain.stream()
                .map(hop -> rateLimitService.nextResetTime(hop.getAccount().getInterval()))
                .min(Instant::compareTo)
                .orElse(now.plusSeconds(intervalSeconds));

        Instant maxScheduled = alumniRepository.findMaxScheduledByStatus(AlumniStatus.SCHEDULED)
                .map(existing -> existing.plusSeconds(intervalSeconds))
                .orElse(earliestReset);

        Instant nextSlot = earliestReset.isAfter(maxScheduled) ? earliestReset : maxScheduled;
        alumni.setRetryCount(alumni.getRetryCount() + 1);
        alumni.setStatus(AlumniStatus.SCHEDULED);
        alumni.setScheduled(nextSlot);
        alumni.setError(resolvedError);

        if (!outboxEventRepository.existsByAggregateIdAndStatus(username, OutboxStatus.PENDING)) {
            outboxEventRepository.save(new OutboxEvent("ALUMNI", username, "RESCHEDULE", "{}"));
        }
        return ProcessOutcome.RESCHEDULED;
    }

    public enum ProcessOutcome {
        SUCCEEDED,
        FAILED,
        RESCHEDULED,
        SKIPPED
    }
}
