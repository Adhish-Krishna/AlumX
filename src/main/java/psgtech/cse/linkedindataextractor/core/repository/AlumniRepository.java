package psgtech.cse.linkedindataextractor.core.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;

public interface AlumniRepository extends JpaRepository<Alumni, String> {

    Page<Alumni> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Alumni> findByStatusOrderByCreatedAtDesc(AlumniStatus status, Pageable pageable);

    Page<Alumni> findByStatusAndFilterMatchedOrderByCreatedAtDesc(
            AlumniStatus status, Boolean filterMatched, Pageable pageable);

    List<Alumni> findAllByUrlIn(Collection<String> urls);

    List<Alumni> findByStatus(AlumniStatus status);

    boolean existsByStatusIn(Collection<AlumniStatus> statuses);

    @Query(value = "SELECT pg_try_advisory_xact_lock(:lockId)", nativeQuery = true)
    Boolean tryAcquireSchedulerLock(@Param("lockId") long lockId);

    @Query(value = "SELECT * FROM alumni WHERE status = 'SCHEDULED' "
            + "ORDER BY scheduled ASC NULLS LAST, created_at ASC, url ASC FOR UPDATE", nativeQuery = true)
    List<Alumni> findScheduledForUpdate();

    @Query(value = "SELECT * FROM alumni WHERE status = 'SCHEDULED' AND (scheduled IS NULL OR scheduled <= :now) "
            + "ORDER BY scheduled ASC NULLS FIRST, created_at ASC, url ASC LIMIT 1 FOR UPDATE SKIP LOCKED",
            nativeQuery = true)
    Optional<Alumni> findNextDueForLease(@Param("now") Instant now);

    @Query("SELECT MAX(a.scheduled) FROM Alumni a WHERE a.status = :status")
    Optional<Instant> findMaxScheduledByStatus(@Param("status") AlumniStatus status);

    @Modifying
    @Query("UPDATE Alumni a SET a.status = psgtech.cse.linkedindataextractor.core.domain.AlumniStatus.SCHEDULED, "
            + "a.scheduled = NULL, a.error = NULL, a.retryCount = 0, a.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE a.status = psgtech.cse.linkedindataextractor.core.domain.AlumniStatus.FAILED")
    int bulkRetryAllFailed();

    @Modifying
    @Query("UPDATE Alumni a SET a.status = psgtech.cse.linkedindataextractor.core.domain.AlumniStatus.SCHEDULED, "
            + "a.scheduled = NULL, a.error = NULL, a.retryCount = 0, a.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE a.status = psgtech.cse.linkedindataextractor.core.domain.AlumniStatus.FAILED AND a.url IN :urls")
    int bulkRetryFailedByUrls(@Param("urls") Collection<String> urls);
}
