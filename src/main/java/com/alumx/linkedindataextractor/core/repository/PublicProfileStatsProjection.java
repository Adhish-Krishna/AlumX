package com.alumx.linkedindataextractor.core.repository;

import java.util.List;

public record PublicProfileStatsProjection(
        long total,
        long companyCount,
        Integer minYear,
        Integer maxYear,
        List<Integer> decades) {
}
