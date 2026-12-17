package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServiceRetryTest {

    @Mock private AlumniRepository alumniRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private NoteRepository noteRepository;
    @Mock private OutboxEventRepository outboxEventRepository;

    private ProfileService profileService;

    @BeforeEach
    void setUp() {
        profileService = new ProfileService(
                alumniRepository, positionRepository, noteRepository, outboxEventRepository, 100, 25, 500);
    }

    @Test
    void retrySingleResetsFailedProfileToScheduledAndCreatesOutboxEvent() {
        Alumni alumni = new Alumni("ada-lovelace", AlumniStatus.FAILED, Instant.now());
        alumni.setError("RATE_LIMIT_EXHAUSTED");
        alumni.setRetryCount(1);

        when(alumniRepository.findById("ada-lovelace")).thenReturn(Optional.of(alumni));
        when(outboxEventRepository.existsByAggregateIdAndStatus("ada-lovelace", OutboxStatus.PENDING))
                .thenReturn(false);

        RetryResponse response = profileService.retrySingle("ada-lovelace");

        assertThat(response.retriedCount()).isEqualTo(1);
        assertThat(alumni.getStatus()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(alumni.getScheduled()).isNull();
        assertThat(alumni.getError()).isNull();
        assertThat(alumni.getRetryCount()).isZero();
        verify(outboxEventRepository).save(any());
    }
}
