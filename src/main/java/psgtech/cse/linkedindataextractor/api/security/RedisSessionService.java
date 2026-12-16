package psgtech.cse.linkedindataextractor.api.security;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class RedisSessionService {

    private static final String KEY_PREFIX = "lpe:session:";

    private final StringRedisTemplate redisTemplate;
    private final Duration sessionTtl;

    public RedisSessionService(StringRedisTemplate redisTemplate, SecurityProperties properties) {
        this.redisTemplate = redisTemplate;
        this.sessionTtl = Duration.ofSeconds(properties.getJwtExpirationSeconds());
    }

    public void createSession(String sessionId, String username) {
        redisTemplate.opsForValue().set(KEY_PREFIX + sessionId, username, sessionTtl);
    }

    public boolean isSessionActive(String sessionId, String username) {
        String storedUsername = redisTemplate.opsForValue().get(KEY_PREFIX + sessionId);
        return username.equals(storedUsername);
    }

    public void revokeSession(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            redisTemplate.delete(KEY_PREFIX + sessionId);
        }
    }
}
