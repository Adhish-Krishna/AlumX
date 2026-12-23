package com.alumx.linkedindataextractor.api.service;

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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.AdminProfileListResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfileStatsResponse;
import com.alumx.linkedindataextractor.core.domain.Alumni;
import com.alumx.linkedindataextractor.core.domain.AlumniStatus;
import com.alumx.linkedindataextractor.core.exception.BadRequestException;
import com.alumx.linkedindataextractor.core.exception.ConflictException;
import com.alumx.linkedindataextractor.core.repository.AdminStatusCountsProjection;
import com.alumx.linkedindataextractor.core.repository.AlumniRepository;
import com.alumx.linkedindataextractor.core.repository.AlumniSearchCriteria;
import com.alumx.linkedindataextractor.core.repository.NoteRepository;
import com.alumx.linkedindataextractor.core.repository.PositionRepository;
import com.alumx.linkedindataextractor.core.repository.PublicProfileStatsProjection;

@ExtendWith(MockitoExtension.class)
class ProfileServicePublicAndDeleteTest {

    @Mock private AlumniRepository alumniRepository;
    @Mock private PositionRepository positionRepository;
    @Mock private NoteRepository noteRepository;

    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(
                alumniRepository, positionRepository, noteRepository, 100, 25, 500);
    }

    @Test
    void listPublicProfilesReturnsYearGroupedResultsWithPaginationAndMatchedFilter() {
        Alumni a2025One = new Alumni("alice-25", AlumniStatus.FINISHED, null);
        a2025One.setName("Alice");
        a2025One.setFilterMatched(true);
        a2025One.setYear(2025);

        Alumni a2025Two = new Alumni("bob-25", AlumniStatus.FINISHED, null);
        a2025Two.setName("Bob");
        a2025Two.setFilterMatched(true);
        a2025Two.setYear(2025);

        Alumni a2024 = new Alumni("charlie-24", AlumniStatus.FINISHED, null);
        a2024.setName("Charlie");
        a2024.setFilterMatched(true);
        a2024.setYear(2024);

        Alumni aNullYear = new Alumni("no-year", AlumniStatus.FINISHED, null);
        aNullYear.setName("Dana");
        aNullYear.setFilterMatched(true);
        aNullYear.setYear(null);

        PageRequest pageable = PageRequest.of(0, 4);
        when(alumniRepository.findPublicOrderedByMatched(AlumniStatus.FINISHED, true, pageable))
                .thenReturn(new PageImpl<>(List.of(a2024, a2025One, a2025Two, aNullYear), pageable, 12));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(
                List.of("charlie-24", "alice-25", "bob-25", "no-year")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(
                List.of("charlie-24", "alice-25", "bob-25", "no-year")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.listPublicProfiles(4, 0, true, null, null);

        assertThat(res.groups()).hasSize(3);
        assertThat(res.groups().get(0).year()).isEqualTo(2024);
        assertThat(res.groups().get(0).profiles())
                .extracting("name")
                .containsExactly("Charlie");
        assertThat(res.groups().get(1).year()).isEqualTo(2025);
        assertThat(res.groups().get(1).profiles())
                .extracting("name")
                .containsExactly("Alice", "Bob");
        assertThat(res.groups().get(2).year()).isNull();
        assertThat(res.groups().get(2).profiles())
                .extracting("name")
                .containsExactly("Dana");
        assertThat(res.page()).isZero();
        assertThat(res.limit()).isEqualTo(4);
        assertThat(res.total()).isEqualTo(12);
        assertThat(res.hasNext()).isTrue();
    }

    @Test
    void listPublicProfilesWithoutMatchedParamReturnsAllFinishedGrouped() {
        Alumni alumni = new Alumni("jane-doe", AlumniStatus.FINISHED, null);
        alumni.setName("Jane Doe");
        alumni.setFilterMatched(false);
        alumni.setYear(2023);

        PageRequest pageable = PageRequest.of(0, 25);
        when(alumniRepository.findPublicOrdered(AlumniStatus.FINISHED, pageable))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 1));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("jane-doe")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("jane-doe")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.listPublicProfiles(null, null, null, null, null);

        assertThat(res.groups()).hasSize(1);
        assertThat(res.groups().get(0).year()).isEqualTo(2023);
        assertThat(res.groups().get(0).profiles()).hasSize(1);
        assertThat(res.groups().get(0).profiles().get(0).name()).isEqualTo("Jane Doe");
        assertThat(res.page()).isZero();
        assertThat(res.limit()).isEqualTo(25);
        assertThat(res.total()).isEqualTo(1);
        assertThat(res.hasNext()).isFalse();
        verify(alumniRepository).findPublicOrdered(AlumniStatus.FINISHED, pageable);
    }

    @Test
    void listAdminProfilesSupportsPaginationAndAggregateCounts() {
        Alumni alumni = new Alumni("john-doe", AlumniStatus.FAILED, null);
        alumni.setName("John Doe");
        alumni.setFilterMatched(false);

        PageRequest pageable = PageRequest.of(1, 10);
        when(alumniRepository.findAdminOrderedByStatusAndMatched(AlumniStatus.FAILED, false, pageable))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 11));
        when(alumniRepository.countAdminStatuses())
                .thenReturn(new AdminStatusCountsProjection(50, 10, 0, 2, 23, 15, 4));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("john-doe")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("john-doe")))
                .thenReturn(List.of());

        AdminProfileListResponse res = service.listAdminProfiles(10, 1, AlumniStatus.FAILED, false);

        assertThat(res.items()).hasSize(1);
        assertThat(res.items().get(0).slug()).isEqualTo("john-doe");
        assertThat(res.counts().all()).isEqualTo(50);
        assertThat(res.counts().failed()).isEqualTo(15);
        assertThat(res.counts().needsReview()).isEqualTo(4);
        assertThat(res.page()).isEqualTo(1);
        assertThat(res.limit()).isEqualTo(10);
        assertThat(res.total()).isEqualTo(11);
        assertThat(res.hasNext()).isFalse();
    }

    @Test
    void getPublicProfileStatsReturnsProjectionValues() {
        when(alumniRepository.getPublicProfileStats(true))
                .thenReturn(new PublicProfileStatsProjection(120, 42, 1995, 2025, List.of(1990, 2000, 2010, 2020)));

        PublicProfileStatsResponse res = service.getPublicProfileStats(true);

        assertThat(res.total()).isEqualTo(120);
        assertThat(res.companyCount()).isEqualTo(42);
        assertThat(res.minYear()).isEqualTo(1995);
        assertThat(res.maxYear()).isEqualTo(2025);
        assertThat(res.decades()).containsExactly(1990, 2000, 2010, 2020);
    }

    @Test
    void listPublicProfilesWithYearRangeDelegatesToSearchAlumni() {
        Alumni alumni = new Alumni("dec-2015", AlumniStatus.FINISHED, null);
        alumni.setName("Meera");
        alumni.setYear(2015);
        PageRequest pageable = PageRequest.of(0, 24);
        when(alumniRepository.searchAlumni(any(AlumniSearchCriteria.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 1));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("dec-2015")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("dec-2015")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.listPublicProfiles(24, 0, true, 2010, 2019);

        ArgumentCaptor<AlumniSearchCriteria> captor = ArgumentCaptor.forClass(AlumniSearchCriteria.class);
        verify(alumniRepository).searchAlumni(captor.capture(), eq(pageable));
        assertThat(captor.getValue().yearFrom()).isEqualTo(2010);
        assertThat(captor.getValue().yearTo()).isEqualTo(2019);
        assertThat(captor.getValue().status()).isEqualTo(AlumniStatus.FINISHED);
        assertThat(captor.getValue().filterMatched()).isTrue();
        assertThat(res.groups()).hasSize(1);
        assertThat(res.groups().get(0).year()).isEqualTo(2015);
    }

    @Test
    void searchPublicProfilesEnforcesFinishedAndExcludesSlug() {
        Alumni alumni = new Alumni("arjun-22", AlumniStatus.FINISHED, null);
        alumni.setName("Arjun Rao");
        alumni.setYear(2022);

        PageRequest pageable = PageRequest.of(0, 10);
        when(alumniRepository.searchAlumni(any(AlumniSearchCriteria.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 1));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("arjun-22")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("arjun-22")))
                .thenReturn(List.of());

        PublicProfilePageResponse res = service.searchPublicProfiles(
                "  google 2022  ", "Arjun", "Google", "Engineer", "NIT", 2022, 2020, 2025, true, 10, 0);

        ArgumentCaptor<AlumniSearchCriteria> captor = ArgumentCaptor.forClass(AlumniSearchCriteria.class);
        verify(alumniRepository).searchAlumni(captor.capture(), eq(pageable));
        AlumniSearchCriteria criteria = captor.getValue();
        assertThat(criteria.query()).isEqualTo("google 2022");
        assertThat(criteria.name()).isEqualTo("Arjun");
        assertThat(criteria.company()).isEqualTo("Google");
        assertThat(criteria.position()).isEqualTo("Engineer");
        assertThat(criteria.education()).isEqualTo("NIT");
        assertThat(criteria.year()).isEqualTo(2022);
        assertThat(criteria.yearFrom()).isEqualTo(2020);
        assertThat(criteria.yearTo()).isEqualTo(2025);
        assertThat(criteria.status()).isEqualTo(AlumniStatus.FINISHED);
        assertThat(criteria.filterMatched()).isTrue();
        assertThat(criteria.includeSlugInQuery()).isFalse();
        assertThat(criteria.orderByYearAsc()).isTrue();

        assertThat(res.groups()).hasSize(1);
        assertThat(res.groups().get(0).year()).isEqualTo(2022);
    }

    @Test
    void searchAdminProfilesIncludesSlugAndReturnsPagedItems() {
        Alumni alumni = new Alumni("priya-slug", AlumniStatus.SCHEDULED, null);
        alumni.setName("Priya");

        PageRequest pageable = PageRequest.of(0, 20);
        when(alumniRepository.searchAlumni(any(AlumniSearchCriteria.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(alumni), pageable, 1));
        when(alumniRepository.countAdminStatuses())
                .thenReturn(new AdminStatusCountsProjection(5, 2, 0, 0, 2, 1, 0));
        when(positionRepository.findByAlumniUrlInOrderByCreatedAtDesc(List.of("priya-slug")))
                .thenReturn(List.of());
        when(noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(List.of("priya-slug")))
                .thenReturn(List.of());

        AdminProfileListResponse res = service.searchAdminProfiles(
                "priya-slug", null, null, null, "   ", null, AlumniStatus.SCHEDULED, null, 20, 0);

        ArgumentCaptor<AlumniSearchCriteria> captor = ArgumentCaptor.forClass(AlumniSearchCriteria.class);
        verify(alumniRepository).searchAlumni(captor.capture(), eq(pageable));
        AlumniSearchCriteria criteria = captor.getValue();
        assertThat(criteria.includeSlugInQuery()).isTrue();
        assertThat(criteria.orderByYearAsc()).isFalse();
        assertThat(criteria.education()).isNull();
        assertThat(criteria.status()).isEqualTo(AlumniStatus.SCHEDULED);
        assertThat(res.items()).hasSize(1);
        assertThat(res.counts().all()).isEqualTo(5);
    }

    @Test
    void searchRejectsInvalidYearAndOverlongQueryAndOverflowPagination() {
        assertThatThrownBy(() -> service.searchPublicProfiles(
                null, null, null, null, null, 1800, null, null, null, 10, 0))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listPublicProfiles(10, 0, true, 2025, 2020))
                .isInstanceOf(BadRequestException.class);

        String overlong = "a".repeat(101);
        assertThatThrownBy(() -> service.searchAdminProfiles(
                overlong, null, null, null, null, null, null, null, 10, 0))
                .isInstanceOf(BadRequestException.class);

        assertThatThrownBy(() -> service.listAdminProfiles(100, 30_000_000, null, null))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void deleteProfileRemovesAlumni() {
        Alumni alumni = new Alumni("john-doe", AlumniStatus.FINISHED, null);
        when(alumniRepository.findById("john-doe")).thenReturn(Optional.of(alumni));

        service.deleteProfile("john-doe");

        verify(alumniRepository).delete(alumni);
    }

    @Test
    void deleteProfileRejectsProcessingRecord() {
        Alumni alumni = new Alumni("busy-user", AlumniStatus.PROCESSING, null);
        when(alumniRepository.findById("busy-user")).thenReturn(Optional.of(alumni));

        assertThatThrownBy(() -> service.deleteProfile("busy-user"))
                .isInstanceOf(ConflictException.class);

        verify(alumniRepository, never()).delete(any());
    }
}
