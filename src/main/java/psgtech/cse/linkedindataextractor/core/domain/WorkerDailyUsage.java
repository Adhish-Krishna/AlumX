package psgtech.cse.linkedindataextractor.core.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "worker_daily_usage")
public class WorkerDailyUsage {

    @EmbeddedId
    private Key id;

    @Column(name = "leased_count", nullable = false)
    private int leasedCount;

    protected WorkerDailyUsage() {
    }

    public WorkerDailyUsage(UUID workerId, LocalDate usageDate, int leasedCount) {
        this.id = new Key(workerId, usageDate);
        this.leasedCount = leasedCount;
    }

    public Key getId() {
        return id;
    }

    public int getLeasedCount() {
        return leasedCount;
    }

    public void setLeasedCount(int leasedCount) {
        this.leasedCount = leasedCount;
    }

    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "worker_id", nullable = false)
        private UUID workerId;

        @Column(name = "usage_date", nullable = false)
        private LocalDate usageDate;

        protected Key() {
        }

        public Key(UUID workerId, LocalDate usageDate) {
            this.workerId = workerId;
            this.usageDate = usageDate;
        }

        public UUID getWorkerId() {
            return workerId;
        }

        public LocalDate getUsageDate() {
            return usageDate;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key key)) return false;
            return Objects.equals(workerId, key.workerId) && Objects.equals(usageDate, key.usageDate);
        }

        @Override
        public int hashCode() {
            return Objects.hash(workerId, usageDate);
        }
    }
}
