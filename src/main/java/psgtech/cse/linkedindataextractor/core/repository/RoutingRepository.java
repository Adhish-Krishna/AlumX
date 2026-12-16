package psgtech.cse.linkedindataextractor.core.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.Routing;

public interface RoutingRepository extends JpaRepository<Routing, UUID> {
    boolean existsByNameIgnoreCase(String name);
}
