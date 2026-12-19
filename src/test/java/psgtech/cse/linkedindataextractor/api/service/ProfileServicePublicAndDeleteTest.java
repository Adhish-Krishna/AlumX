package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.exception.ConflictException;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;

@ExtendWith(MockitoExtension.class)
class ProfileServicePublicAndDeleteTest {

    @Mock private AlumniRepository alumniRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private NoteRepository noteRepository;
    @Mock private OutboxEventRepository outboxEventRepository;

    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(
                alumniRepository, positionRepository, noteRepository, outboxEventRepository, 100, 25, 500);
    }

    @Test
    void listPublicProfilesReturnsOnlyFinishedWithPaginationAndMatchedFilter() {
        Alumni alumni = new Alumni("john-doe", AlumniStatus.FINISHED, null);
        alumni.setName("John Doe");
        alumni.setFilterMatched(true);
        alumni.setYear(2024);

        PageRequest pageable = PageRequest.of(0, 10);
        when(alumniRepository.findByStatusAndFilterMatchedOrderByCreatedAtDesc(
                AlumniStatus.FINISHED, true, pageable))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 12));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("john-doe")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("john-doe")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.listPublicProfiles(10, 0, true);

        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).name()).isEqualTo("John Doe");
        assertThat(res.items().get(0).filterMatched()).isTrue();
        assertThat(res.page()).isZero();
        assertThat(res.limit()).isEqualTo(10);
        assertThat(res.total()).isEqualTo(12);
        assertThat(res.hasNext()).isTrue();
    }

    @Test
    void listPublicProfilesWithoutMatchedParamReturnsAllFinished() {
        Alumni alumni = new Alumni("jane-doe", AlumniStatus.FINISHED, null);
        alumni.setName("Jane Doe");
        alumni.setFilterMatched(false);

        PageRequest pageable = PageRequest.of(0, 25);
        when(alumniRepository.findByStatusOrderByCreatedAtDesc(AlumniStatus.FINISHED, pageable))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 1));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("jane-doe")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("jane-doe")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.listPublicProfiles(null, null, null);

        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).name()).isEqualTo("Jane Doe");
        assertThat(res.page()).isZero();
        assertThat(res.limit()).isEqualTo(25);
        assertThat(res.total()).isEqualTo(1);
        assertThat(res.hasNext()).isFalse();
        verify(alumniRepository).findByStatusOrderByCreatedAtDesc(AlumniStatus.FINISHED, pageable);
    }

    @Test
    void deleteProfileRemovesOutboxAndAlumni() {
        Alumni alumni = new Alumni("john-doe", AlumniStatus.FINISHED, null);
        when(alumniRepository.findById("john-doe")).thenReturn(Optional.of(alumni));

        service.deleteProfile("john-doe");

        verify(outboxEventRepository).deleteByAggregateTypeAndAggregateId("ALUMNI", "john-doe");
        verify(alumniRepository).delete(alumni);
    }

    @Test
    void deleteProfileRejectsProcessingRecord() {
        Alumni alumni = new Alumni("busy-user", AlumniStatus.PROCESSING, null);
        when(alumniRepository.findById("busy-user")).thenReturn(Optional.of(alumni));

        assertThatThrownBy(() -> service.deleteProfile("busy-user"))
                .isInstanceOf(ConflictException.class);

        verify(outboxEventRepository, never()).deleteByAggregateTypeAndAggregateId(any(), eq("busy-user"));
        verify(alumniRepository, never()).delete(any());
    }
}
