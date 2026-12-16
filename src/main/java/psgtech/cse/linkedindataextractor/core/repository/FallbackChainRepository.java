package psgtech.cse.linkedindataextractor.core.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.FallbackChain;

public interface FallbackChainRepository extends JpaRepository<FallbackChain, UUID> {

    @EntityGraph(attributePaths = {"account"})
    List<FallbackChain> findByRoutingIdOrderByPositionAsc(UUID routingId);

    void deleteByRoutingId(UUID routingId);
}
