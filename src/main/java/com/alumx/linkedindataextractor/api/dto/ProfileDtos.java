package com.alumx.linkedindataextractor.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import com.alumx.linkedindataextractor.core.domain.AlumniStatus;

public final class ProfileDtos {

    private ProfileDtos() {
    }

    public record PublicAlumniProfileResponse(
            @JsonProperty("Name") String name,
            @JsonProperty("Profile Pic") String profilePic,
            @JsonProperty("Latest Company") String latestCompany,
            @JsonProperty("Latest Position") String latestPosition,
            @JsonProperty("Education") String education,
            @JsonProperty("Filter") Boolean filterMatched,
            @JsonProperty("Year") Integer year,
            @JsonProperty("LinkedIn URL") String linkedInUrl,
            @JsonProperty("notes") List<String> notes) {
    }

    public record PublicAlumniYearGroup(
            Integer year,
            List<PublicAlumniProfileResponse> profiles) {
    }

    public record PublicProfilePageResponse(
            List<PublicAlumniYearGroup> groups,
            int page,
            int limit,
            long total,
            boolean hasNext) {
    }

    public record PublicProfileStatsResponse(
            long total,
            long companyCount,
            Integer minYear,
            Integer maxYear,
            List<Integer> decades) {
    }

    public record PositionItem(
            String companyName,
            String companyLogo,
            String position,
            boolean latest) {
    }

    public record NoteItem(
            UUID id,
            String note,
            Instant createdAt) {
    }

    public record CreateNoteRequest(
            @NotBlank(message = "Note must not be blank")
            @Size(max = 2000, message = "Note must be at most 2000 characters")
            String note) {
    }

    public record UpdateNoteRequest(
            @NotBlank(message = "Note must not be blank")
            @Size(max = 2000, message = "Note must be at most 2000 characters")
            String note) {
    }

    public record DetailedProfileResponse(
            String slug,
            String linkedInUrl,
            String name,
            String profilePic,
            String education,
            Integer year,
            Boolean filterMatched,
            boolean filterManualOverride,
            AlumniStatus status,
            Instant scheduled,
            String error,
            List<PositionItem> positions,
            List<String> notes,
            List<NoteItem> noteItems,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record AdminProfileCounts(
            long all,
            long scheduled,
            long pending,
            long processing,
            long finished,
            long failed,
            long needsReview) {
    }

    public record AdminProfileListResponse(
            List<DetailedProfileResponse> items,
            AdminProfileCounts counts,
            int page,
            int limit,
            long total,
            boolean hasNext) {
    }

    public record UpdateFilterRequest(
            @NotNull(message = "filterMatched is required")
            Boolean filterMatched,
            @Min(value = 1900, message = "year must be >= 1900")
            @Max(value = 2100, message = "year must be <= 2100")
            Integer year,
            Boolean manualOverride) {
    }

    public record BulkRetryRequest(
            @Size(max = 500, message = "At most 500 URLs can be retried in one request")
            List<@NotBlank(message = "URL/slug must not be blank") @Size(max = 500) String> urls,
            boolean retryAllFailed) {
    }

    public record RetryResponse(int retriedCount) {
    }
}
