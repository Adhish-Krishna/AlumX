package psgtech.cse.linkedindataextractor.api.security;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.AuthRateLimit;
import psgtech.cse.linkedindataextractor.core.exception.RateLimitExceededException;
import psgtech.cse.linkedindataextractor.core.repository.AuthRateLimitRepository;

/**
 * PostgreSQL-backed fixed-window rate limiter for auth endpoints, removing Redis dependency.
 */
@Service
public class PostgresRateLimiter {

    private final AuthRateLimitRepository repository;
    private final Clock clock;

    public PostgresRateLimiter(AuthRateLimitRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void enforceLimit(String key, int maxAttempts, int windowSeconds) {
        Instant now = clock.instant();
        AuthRateLimit entry = repository.findById(key).orElse(null);
        if (entry == null || !entry.getWindowResetAt().isAfter(now)) {
            repository.save(new AuthRateLimit(key, 1, now.plusSeconds(windowSeconds)));
            return;
        }
        int nextAttempts = entry.getAttempts() + 1;
        entry.setAttempts(nextAttempts);
        repository.save(entry);
        if (nextAttempts > maxAttempts) {
            throw new RateLimitExceededException("RATE_LIMITED", "Too many authentication attempts. Please try again later.");
        }
    }
}
