package psgtech.cse.linkedindataextractor.api.security;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import psgtech.cse.linkedindataextractor.core.exception.RateLimitExceededException;

@Service
public class RedisRateLimiter {

    private final StringRedisTemplate redisTemplate;

    public RedisRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void enforceLimit(String key, int maxAttempts, int windowSeconds) {
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            redisTemplate.expire(key, Duration.ofSeconds(windowSeconds));
        }
        if (count != null && count > maxAttempts) {
            throw new RateLimitExceededException(
                    "RATE_LIMIT_EXCEEDED",
                    "Too many attempts. Please try again later.");
        }
    }
}
