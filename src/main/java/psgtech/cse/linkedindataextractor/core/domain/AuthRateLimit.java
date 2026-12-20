package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "auth_rate_limits")
public class AuthRateLimit {

    @Id
    @Column(length = 255)
    private String key;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "window_reset_at", nullable = false)
    private Instant windowResetAt;

    protected AuthRateLimit() {
    }

    public AuthRateLimit(String key, int attempts, Instant windowResetAt) {
        this.key = key;
        this.attempts = attempts;
        this.windowResetAt = windowResetAt;
    }

    public String getKey() {
        return key;
    }

    public int getAttempts() {
        return attempts;
    }

    public void setAttempts(int attempts) {
        this.attempts = attempts;
    }

    public Instant getWindowResetAt() {
        return windowResetAt;
    }

    public void setWindowResetAt(Instant windowResetAt) {
        this.windowResetAt = windowResetAt;
    }
}
