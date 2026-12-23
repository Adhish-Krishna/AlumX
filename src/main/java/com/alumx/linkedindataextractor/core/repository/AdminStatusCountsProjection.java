package com.alumx.linkedindataextractor.core.repository;

public record AdminStatusCountsProjection(
        long all,
        long scheduled,
        long pending,
        long processing,
        long finished,
        long failed,
        long needsReview) {
}
