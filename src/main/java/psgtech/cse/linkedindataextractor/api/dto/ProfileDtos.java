package psgtech.cse.linkedindataextractor.api.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;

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

    public record PositionItem(
            String companyName,
            String companyLogo,
            String position,
            boolean latest) {
    }

    public record DetailedProfileResponse(
            String slug,
            String linkedInUrl,
            String name,
            String profilePic,
            String education,
            Integer year,
            Boolean filterMatched,
            AlumniStatus status,
            Instant scheduled,
            String error,
            List<PositionItem> positions,
            List<String> notes,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record BulkRetryRequest(
            @Size(max = 500, message = "At most 500 URLs can be retried in one request")
            List<@NotBlank(message = "URL/slug must not be blank") @Size(max = 500) String> urls,
            boolean retryAllFailed) {
    }

    public record RetryResponse(int retriedCount) {
    }
}
