package psgtech.cse.linkedindataextractor.processor.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;

@ExtendWith(MockitoExtension.class)
class IstRateLimitServiceTest {

    // 2026-11-14T09:30:00Z = 2026-11-14T15:00:00+05:30 (3:00 PM IST)
    private static final Instant IST_3PM = Instant.parse("2026-11-14T09:30:00Z");

    @Mock
    private StringRedisTemplate redis;

    @Mock
    private ValueOperations<String, String> valueOps;

    private IstRateLimitService service;

    @BeforeEach
    void setUp() {
        service = new IstRateLimitService(redis, Clock.fixed(IST_3PM, ZoneOffset.UTC));
    }

    @Test
    void computesCalendarAlignedIstResetBoundaries() {
        // DAY resets at 12:00 AM IST next day (Nov 15 00:00 IST = Nov 14 18:30Z)
        assertThat(service.nextResetTime(RateLimitInterval.DAY))
                .isEqualTo(Instant.parse("2026-11-14T18:30:00Z"));

        // MONTH resets at 12:00 AM IST on 1st of next month (Dec 1 00:00 IST = Nov 30 18:30Z)
        assertThat(service.nextResetTime(RateLimitInterval.MONTH))
                .isEqualTo(Instant.parse("2026-11-30T18:30:00Z"));

        // HOUR resets at 4:00 PM IST = 10:30Z
        assertThat(service.nextResetTime(RateLimitInterval.HOUR))
                .isEqualTo(Instant.parse("2026-11-14T10:30:00Z"));
    }

    @Test
    void tryConsumeIncrementsAndSetsExpiryOnFirstUse() {
        UUID accountId = UUID.randomUUID();
        String key = service.rateLimitKey(accountId, RateLimitInterval.DAY, IST_3PM);

        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(key)).thenReturn(1L, 31L);

        assertThat(service.tryConsume(accountId, 30, RateLimitInterval.DAY)).isTrue();
        verify(redis).expireAt(key, Instant.parse("2026-11-14T18:30:00Z"));

        assertThat(service.tryConsume(accountId, 30, RateLimitInterval.DAY)).isFalse();
    }
}
