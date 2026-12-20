package psgtech.cse.linkedindataextractor.core.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import psgtech.cse.linkedindataextractor.core.domain.ProfileLease;

public interface ProfileLeaseRepository extends JpaRepository<ProfileLease, String> {

    List<ProfileLease> findByExpiresAtBefore(Instant now);

    Optional<ProfileLease> findByUrlAndWorkerId(String url, UUID workerId);

    List<ProfileLease> findByWorkerIdIn(List<UUID> workerIds);

    @Modifying
    @Query("DELETE FROM ProfileLease l WHERE l.url = :url")
    void deleteByUrl(@Param("url") String url);
}
