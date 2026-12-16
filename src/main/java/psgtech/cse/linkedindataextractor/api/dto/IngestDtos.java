package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public final class IngestDtos {

    private IngestDtos() {
    }

    public record IngestRequest(
            @NotBlank(message = "LinkedIn URL is required")
            @Size(max = 500, message = "URL length must not exceed 500 characters")
            String url,

            Instant scheduled,

            @Size(max = 20, message = "At most 20 notes per profile")
            List<@NotBlank(message = "Note must not be blank") @Size(max = 1000, message = "Note max length is 1000") String> notes) {
    }

    public record BatchIngestRequest(
            @NotEmpty(message = "Profiles list must not be empty")
            @Size(max = 500, message = "Batch size must not exceed 500 profiles")
            List<@Valid IngestRequest> profiles) {
    }

    public record IngestItemResult(
            String slug,
            String linkedInUrl,
            String status,
            boolean duplicate) {
    }

    public record IngestResponse(
            List<IngestItemResult> results,
            int createdCount,
            int duplicateCount) {
    }
}
