package psgtech.cse.linkedindataextractor.core.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.LinkedInAccount;

public interface LinkedInAccountRepository extends JpaRepository<LinkedInAccount, UUID> {
    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);

    List<LinkedInAccount> findAllByOrderByCreatedAtAsc();
}
