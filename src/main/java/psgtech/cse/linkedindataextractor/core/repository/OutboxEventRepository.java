package psgtech.cse.linkedindataextractor.core.repository;

import java.util.UUID;
import java.util.List;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.OutboxEvent;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Query(value = "SELECT * FROM outbox WHERE status = 'PENDING' ORDER BY created_at FOR UPDATE SKIP LOCKED LIMIT :batchSize", nativeQuery = true)
    List<OutboxEvent> lockPending(@Param("batchSize") int batchSize);

    boolean existsByAggregateIdAndStatus(String aggregateId, OutboxStatus status);

    void deleteByAggregateTypeAndAggregateId(String aggregateType, String aggregateId);
}
