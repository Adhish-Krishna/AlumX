package psgtech.cse.linkedindataextractor.core.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import psgtech.cse.linkedindataextractor.core.domain.Note;

public interface NoteRepository extends JpaRepository<Note, UUID> {
    List<Note> findByAlumniUrlInOrderByCreatedAtAsc(Collection<String> urls);

    List<Note> findByAlumniUrlOrderByCreatedAtAsc(String url);
}
