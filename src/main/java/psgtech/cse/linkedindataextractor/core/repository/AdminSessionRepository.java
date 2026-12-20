package psgtech.cse.linkedindataextractor.core.repository;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import psgtech.cse.linkedindataextractor.core.domain.AdminSession;

public interface AdminSessionRepository extends JpaRepository<AdminSession, UUID> {

    @Modifying
    @Query("DELETE FROM AdminSession s WHERE s.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
