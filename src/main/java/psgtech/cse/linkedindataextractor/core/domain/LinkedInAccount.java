package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "linked_in_accounts")
public class LinkedInAccount {

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "cookie", nullable = false, columnDefinition = "TEXT")
    private String cookie;

    @Column(name = "user_agent", nullable = false, columnDefinition = "TEXT")
    private String userAgent;

    @Column(name = "rate_limit", nullable = false)
    private Integer rateLimit;

    @Enumerated(EnumType.STRING)
    @Column(name = "interval", nullable = false, length = 16)
    private RateLimitInterval interval;

    @Column(name = "consecutive_errors", nullable = false)
    private int consecutiveErrors = 0;

    @Column(name = "blocked", nullable = false)
    private boolean blocked = false;

    @Column(name = "blocked_at")
    private Instant blockedAt;

    @Column(name = "blocked_reason", length = 255)
    private String blockedReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LinkedInAccount() {
    }

    public LinkedInAccount(UUID id, String name, String encryptedCookie, String encryptedUserAgent,
                           Integer rateLimit, RateLimitInterval interval) {
        this.id = id;
        this.name = name;
        this.cookie = encryptedCookie;
        this.userAgent = encryptedUserAgent;
        this.rateLimit = rateLimit;
        this.interval = interval;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCookie() {
        return cookie;
    }

    public void setCookie(String cookie) {
        this.cookie = cookie;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public void setUserAgent(String userAgent) {
        this.userAgent = userAgent;
    }

    public Integer getRateLimit() {
        return rateLimit;
    }

    public void setRateLimit(Integer rateLimit) {
        this.rateLimit = rateLimit;
    }

    public RateLimitInterval getInterval() {
        return interval;
    }

    public void setInterval(RateLimitInterval interval) {
        this.interval = interval;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public int getConsecutiveErrors() {
        return consecutiveErrors;
    }

    public void setConsecutiveErrors(int consecutiveErrors) {
        this.consecutiveErrors = consecutiveErrors;
    }

    public boolean isBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public Instant getBlockedAt() {
        return blockedAt;
    }

    public void setBlockedAt(Instant blockedAt) {
        this.blockedAt = blockedAt;
    }

    public String getBlockedReason() {
        return blockedReason;
    }

    public void setBlockedReason(String blockedReason) {
        this.blockedReason = blockedReason;
    }

    /**
     * Increments consecutive error count and permanently blocks the account on the 3rd error.
     *
     * @return true if this error transitioned the account into the blocked state
     */
    public boolean recordConsecutiveError(String reason, Instant now) {
        this.consecutiveErrors += 1;
        if (this.consecutiveErrors >= 3 && !this.blocked) {
            this.blocked = true;
            this.blockedAt = now;
            this.blockedReason = reason;
            return true;
        }
        return false;
    }

    public void resetErrorsAndUnblock() {
        this.consecutiveErrors = 0;
        this.blocked = false;
        this.blockedAt = null;
        this.blockedReason = null;
    }
}
