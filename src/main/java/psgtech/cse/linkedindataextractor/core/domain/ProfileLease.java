package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "profile_leases")
public class ProfileLease {

    @Id
    @Column(length = 255)
    private String url;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "worker_id", nullable = false)
    private Worker worker;

    @Column(name = "leased_at", nullable = false)
    private Instant leasedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected ProfileLease() {
    }

    public ProfileLease(String url, Worker worker, Instant leasedAt, Instant expiresAt) {
        this.url = url;
        this.worker = worker;
        this.leasedAt = leasedAt;
        this.expiresAt = expiresAt;
    }

    public String getUrl() {
        return url;
    }

    public Worker getWorker() {
        return worker;
    }

    public Instant getLeasedAt() {
        return leasedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
