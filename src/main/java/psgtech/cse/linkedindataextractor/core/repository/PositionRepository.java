package psgtech.cse.linkedindataextractor.core.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.Position;

public interface PositionRepository extends JpaRepository<Position, UUID> {

    @EntityGraph(attributePaths = {"company"})
    List<Position> findByAlumniUrlInOrderByCreatedAtDesc(Collection<String> urls);

    @EntityGraph(attributePaths = {"company"})
    List<Position> findByAlumniUrlOrderByCreatedAtDesc(String url);

    void deleteByAlumniUrl(String url);
}
