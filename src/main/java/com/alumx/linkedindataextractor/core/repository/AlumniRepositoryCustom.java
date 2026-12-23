package com.alumx.linkedindataextractor.core.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.alumx.linkedindataextractor.core.domain.Alumni;

public interface AlumniRepositoryCustom {

    Page<Alumni> searchAlumni(AlumniSearchCriteria criteria, Pageable pageable);

    AdminStatusCountsProjection countAdminStatuses();

    PublicProfileStatsProjection getPublicProfileStats(Boolean filterMatched);
}
