package com.alumx.linkedindataextractor.core.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import com.alumx.linkedindataextractor.core.domain.Worker;

public interface WorkerRepository extends JpaRepository<Worker, UUID> {

    Optional<Worker> findByTokenHash(String tokenHash);

    List<Worker> findAllByOrderByCreatedAtDesc();

    boolean existsByLastIpAndLastSeenAtAfterAndIdNot(String lastIp, Instant cutoff, UUID excludedId);
}
