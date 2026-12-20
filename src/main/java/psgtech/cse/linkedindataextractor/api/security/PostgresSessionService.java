package psgtech.cse.linkedindataextractor.api.security;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.AdminSession;
import psgtech.cse.linkedindataextractor.core.repository.AdminSessionRepository;

/**
 * PostgreSQL-backed admin session store enabling immediate revocation on logout
 * without requiring Redis.
 */
@Service
public class PostgresSessionService {

    private final AdminSessionRepository sessionRepository;
    private final SecurityProperties properties;
    private final Clock clock;

    public PostgresSessionService(
            AdminSessionRepository sessionRepository,
            SecurityProperties properties,
            Clock clock) {
        this.sessionRepository = sessionRepository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public void createSession(String sessionId, String username) {
        Instant now = clock.instant();
        Instant expiresAt = now.plusSeconds(properties.getJwtExpirationSeconds());
        sessionRepository.deleteExpired(now);
        sessionRepository.save(new AdminSession(UUID.fromString(sessionId), 1, expiresAt, now));
    }

    @Transactional(readOnly = true)
    public boolean isSessionActive(String sessionId, String username) {
        UUID id;
        try {
            id = UUID.fromString(sessionId);
        } catch (IllegalArgumentException ex) {
            return false;
        }
        Instant now = clock.instant();
        return sessionRepository.findById(id)
                .filter(s -> s.getRevokedAt() == null && s.getExpiresAt().isAfter(now))
                .isPresent();
    }

    @Transactional
    public void revokeSession(String sessionId) {
        try {
            UUID id = UUID.fromString(sessionId);
            sessionRepository.findById(id).ifPresent(s -> s.setRevokedAt(clock.instant()));
        } catch (IllegalArgumentException ignored) {
            // Invalid session ID cannot be active.
        }
    }
}
