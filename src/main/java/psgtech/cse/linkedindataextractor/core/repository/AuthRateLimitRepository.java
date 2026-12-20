package psgtech.cse.linkedindataextractor.core.repository;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import psgtech.cse.linkedindataextractor.core.domain.AuthRateLimit;

public interface AuthRateLimitRepository extends JpaRepository<AuthRateLimit, String> {

    @Modifying
    @Query("DELETE FROM AuthRateLimit r WHERE r.windowResetAt < :now")
    int deleteExpired(@Param("now") Instant now);
}
