package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "position")
public class Position {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "url", nullable = false)
    private Alumni alumni;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "position", nullable = false, length = 255)
    private String position;

    @Column(name = "is_latest", nullable = false)
    private boolean isLatest;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Position() {
    }

    public Position(Alumni alumni, Company company, String position, boolean isLatest) {
        this.alumni = alumni;
        this.company = company;
        this.position = position;
        this.isLatest = isLatest;
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Alumni getAlumni() {
        return alumni;
    }

    public Company getCompany() {
        return company;
    }

    public String getPosition() {
        return position;
    }

    public boolean isLatest() {
        return isLatest;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
