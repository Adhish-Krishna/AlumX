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

@Entity
@Table(name = "alumni")
public class Alumni {

    @Id
    @Column(name = "url", nullable = false, length = 255)
    private String url;

    @Column(name = "name", length = 255)
    private String name;

    @Column(name = "profile_pic", columnDefinition = "TEXT")
    private String profilePic;

    @Column(name = "education", columnDefinition = "TEXT")
    private String education;

    @Column(name = "year")
    private Integer year;

    @Column(name = "filter_matched")
    private Boolean filterMatched;

    @Column(name = "filter_manual_override", nullable = false)
    private boolean filterManualOverride = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AlumniStatus status;

    @Column(name = "scheduled")
    private Instant scheduled;

    @Column(name = "error", length = 512)
    private String error;

    @Column(name = "retry_count", nullable = false)
    private int retryCount = 0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Alumni() {
    }

    public Alumni(String urlSlug, AlumniStatus status, Instant scheduled) {
        this.url = urlSlug;
        this.status = status;
        this.scheduled = scheduled;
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

    public String getUrl() {
        return url;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getProfilePic() {
        return profilePic;
    }

    public void setProfilePic(String profilePic) {
        this.profilePic = profilePic;
    }

    public String getEducation() {
        return education;
    }

    public void setEducation(String education) {
        this.education = education;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }

    public Boolean getFilterMatched() {
        return filterMatched;
    }

    public void setFilterMatched(Boolean filterMatched) {
        this.filterMatched = filterMatched;
    }

    public boolean isFilterManualOverride() {
        return filterManualOverride;
    }

    public void setFilterManualOverride(boolean filterManualOverride) {
        this.filterManualOverride = filterManualOverride;
    }

    public AlumniStatus getStatus() {
        return status;
    }

    public void setStatus(AlumniStatus status) {
        this.status = status;
    }

    public Instant getScheduled() {
        return scheduled;
    }

    public void setScheduled(Instant scheduled) {
        this.scheduled = scheduled;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getFullLinkedInUrl() {
        return "https://www.linkedin.com/in/" + url;
    }
}
