package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.CreateNoteRequest;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.NoteItem;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.UpdateNoteRequest;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Note;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServiceRetryTest {

    @Mock private AlumniRepository alumniRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private NoteRepository noteRepository;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(
                alumniRepository, positionRepository, noteRepository, 100, 25, 500);
    }

    @Test
    void retrySingleResetsFailedProfileToScheduled() {
        Alumni alumni = new Alumni("ada-lovelace", AlumniStatus.FAILED, Instant.now());
        alumni.setError("RATE_LIMIT_EXHAUSTED");
        alumni.setRetryCount(1);

        when(alumniRepository.findById("ada-lovelace")).thenReturn(Optional.of(alumni));

        RetryResponse response = profileService.retrySingle("ada-lovelace");

        assertThat(response.retriedCount()).isEqualTo(1);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(alumni.getScheduled()).isNull();
        assertThat(alumni.getError()).isNull();
        assertThat(alumni.getRetryCount()).isZero();
    }

    @Test
    void retrySingleResetsFinishedProfileToScheduled() {
        Alumni alumni = new Alumni("grace-hopper", AlumniStatus.FINISHED, Instant.now());
        when(alumniRepository.findById("grace-hopper")).thenReturn(Optional.of(alumni));

        RetryResponse response = profileService.retrySingle("grace-hopper");

        assertThat(response.retriedCount()).isEqualTo(1);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(alumni.getScheduled()).isNull();
        assertThat(alumni.getError()).isNull();
        assertThat(alumni.getRetryCount()).isZero();
    }

    @Test
    void notesCrudAddsUpdatesAndDeletesNotesForOwnerOnly() {
        Alumni owner = new Alumni("ada-lovelace", AlumniStatus.FINISHED, Instant.now());
        UUID noteId = UUID.randomUUID();
        Note existing = new Note(owner, "Initial note");

        when(alumniRepository.findById("ada-lovelace")).thenReturn(Optional.of(owner));
        when(noteRepository.save(any(Note.class))).thenAnswer(inv -> inv.getArgument(0));
        when(noteRepository.findById(noteId)).thenReturn(Optional.of(existing));

        NoteItem added = profileService.addNote("ada-lovelace", new CreateNoteRequest("  Met at summit  "));
        assertThat(added.note()).isEqualTo("Met at summit");

        NoteItem updated = profileService.updateNote("ada-lovelace", noteId, new UpdateNoteRequest("Updated note"));
        assertThat(updated.note()).isEqualTo("Updated note");

        assertThatThrownBy(() ->
                profileService.updateNote("other-user", noteId, new UpdateNoteRequest("Hijack")))
                .isInstanceOf(ResourceNotFoundException.class);

        profileService.deleteNote("ada-lovelace", noteId);
        verify(noteRepository).delete(existing);
    }
}
