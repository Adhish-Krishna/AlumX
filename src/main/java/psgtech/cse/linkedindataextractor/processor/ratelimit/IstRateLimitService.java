package psgtech.cse.linkedindataextractor.processor.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;

/**
 * Enforces per-account rate limits using calendar-aligned Asia/Kolkata (IST) windows
 * and per-account circuit-breaker flags stored in Redis.
 */
@Service
public class IstRateLimitService {

    public static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter MINUTE_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DateTimeFormatter HOUR_FMT = DateTimeFormatter.ofPattern("yyyyMMddHH");
    private static final DateTimeFormatter DAY_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyyMM");

    private final StringRedisTemplate redis;
    private final Clock clock;

    public IstRateLimitService(StringRedisTemplate redis, Clock clock) {
        this.redis = redis;
        this.clock = clock;
    }

    public boolean tryConsume(UUID accountId, int rateLimit, RateLimitInterval interval) {
        if (rateLimit <= 0) {
            return false;
        }
        Instant now = Instant.now(clock);
        String key = rateLimitKey(accountId, interval, now);
        Long count = redis.opsForValue().increment(key);
        if (count == null) {
            return false;
        }
        if (count == 1L) {
            Instant windowEnd = nextResetTime(interval, now);
            redis.expireAt(key, windowEnd);
        }
        return count <= rateLimit;
    }

    public boolean isAccountBlocked(UUID accountId) {
        return Boolean.TRUE.equals(redis.hasKey(circuitKey(accountId)));
    }

    public void markBlocked(UUID accountId, Duration ttl) {
        redis.opsForValue().set(circuitKey(accountId), "1", ttl);
    }

    public void clearBlock(UUID accountId) {
        redis.delete(circuitKey(accountId));
    }

    public Instant nextResetTime(RateLimitInterval interval) {
        return nextResetTime(interval, Instant.now(clock));
    }

    public Instant nextResetTime(RateLimitInterval interval, Instant now) {
        ZonedDateTime ist = now.atZone(IST);
        return switch (interval) {
            case SECOND -> ist.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1).toInstant();
            case MINUTE -> ist.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1).toInstant();
            case HOUR -> ist.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant();
            case DAY -> ist.toLocalDate().plusDays(1).atStartOfDay(IST).toInstant();
            case MONTH -> ist.toLocalDate().withDayOfMonth(1).plusMonths(1).atStartOfDay(IST).toInstant();
        };
    }

    String rateLimitKey(UUID accountId, RateLimitInterval interval, Instant now) {
        ZonedDateTime ist = now.atZone(IST);
        String bucket = switch (interval) {
            case SECOND -> String.valueOf(ist.toEpochSecond());
            case MINUTE -> MINUTE_FMT.format(ist);
            case HOUR -> HOUR_FMT.format(ist);
            case DAY -> DAY_FMT.format(ist);
            case MONTH -> MONTH_FMT.format(ist);
        };
        return "lpe:ratelimit:" + accountId + ":" + interval.name() + ":" + bucket;
    }

    private static String circuitKey(UUID accountId) {
        return "lpe:circuit:" + accountId;
    }
}
