package com.alumx.linkedindataextractor.core.repository;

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
import com.alumx.linkedindataextractor.core.domain.Alumni;
import com.alumx.linkedindataextractor.core.domain.AlumniStatus;

public interface AlumniRepository extends JpaRepository<Alumni, String>, AlumniRepositoryCustom {

    Page<Alumni> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<Alumni> findByStatusOrderByCreatedAtDesc(AlumniStatus status, Pageable pageable);

    Page<Alumni> findByStatusAndFilterMatchedOrderByCreatedAtDesc(
            AlumniStatus status, Boolean filterMatched, Pageable pageable);

    @Query("SELECT a FROM Alumni a WHERE a.status = :status "
            + "ORDER BY a.year DESC NULLS LAST, a.createdAt DESC, a.url ASC")
    Page<Alumni> findPublicOrdered(@Param("status") AlumniStatus status, Pageable pageable);

    @Query("SELECT a FROM Alumni a WHERE a.status = :status AND a.filterMatched = :matched "
            + "ORDER BY a.year DESC NULLS LAST, a.createdAt DESC, a.url ASC")
    Page<Alumni> findPublicOrderedByMatched(
            @Param("status") AlumniStatus status,
            @Param("matched") Boolean matched,
            Pageable pageable);

    @Query("SELECT a FROM Alumni a ORDER BY a.createdAt DESC, a.url ASC")
    Page<Alumni> findAdminOrdered(Pageable pageable);

    @Query("SELECT a FROM Alumni a WHERE a.status = :status ORDER BY a.createdAt DESC, a.url ASC")
    Page<Alumni> findAdminOrderedByStatus(@Param("status") AlumniStatus status, Pageable pageable);

    @Query("SELECT a FROM Alumni a WHERE a.filterMatched = :matched ORDER BY a.createdAt DESC, a.url ASC")
    Page<Alumni> findAdminOrderedByMatched(@Param("matched") Boolean matched, Pageable pageable);

    @Query("SELECT a FROM Alumni a WHERE a.status = :status AND a.filterMatched = :matched "
            + "ORDER BY a.createdAt DESC, a.url ASC")
    Page<Alumni> findAdminOrderedByStatusAndMatched(
            @Param("status") AlumniStatus status,
            @Param("matched") Boolean matched,
            Pageable pageable);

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
    @Query("UPDATE Alumni a SET a.status = com.alumx.linkedindataextractor.core.domain.AlumniStatus.SCHEDULED, "
            + "a.scheduled = NULL, a.error = NULL, a.retryCount = 0, a.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE a.status = com.alumx.linkedindataextractor.core.domain.AlumniStatus.FAILED")
    int bulkRetryAllFailed();

    @Modifying
    @Query("UPDATE Alumni a SET a.status = com.alumx.linkedindataextractor.core.domain.AlumniStatus.SCHEDULED, "
            + "a.scheduled = NULL, a.error = NULL, a.retryCount = 0, a.updatedAt = CURRENT_TIMESTAMP "
            + "WHERE a.status = com.alumx.linkedindataextractor.core.domain.AlumniStatus.FAILED AND a.url IN :urls")
    int bulkRetryFailedByUrls(@Param("urls") Collection<String> urls);
}
