package com.alumx.linkedindataextractor.core.repository;

import com.alumx.linkedindataextractor.core.domain.AlumniStatus;

public record AlumniSearchCriteria(
        String query,
        String name,
        String company,
        String position,
        String education,
        Integer year,
        AlumniStatus status,
        Boolean filterMatched,
        boolean includeSlugInQuery,
        boolean orderByYearDesc) {
}
