package psgtech.cse.linkedindataextractor.core.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.WorkerInvite;

public interface WorkerInviteRepository extends JpaRepository<WorkerInvite, UUID> {

    Optional<WorkerInvite> findByCodeHash(String codeHash);

    List<WorkerInvite> findByUsedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(Instant now);
}
