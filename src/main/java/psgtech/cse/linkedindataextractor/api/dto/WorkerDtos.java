package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import psgtech.cse.linkedindataextractor.core.domain.WorkerStatus;

public final class WorkerDtos {

    private WorkerDtos() {
    }

    public record RegisterWorkerRequest(
            @NotBlank(message = "Invite code is required")
            @Size(max = 128)
            String inviteCode,
            @Size(max = 100)
            String workerName) {
    }

    public record RegisterWorkerResponse(
            UUID workerId,
            String name,
            String token) {
    }

    public record LeaseJobResponse(
            String slug,
            String linkedInUrl,
            Instant leaseExpiresAt) {
    }

    public record SubmitPositionPayload(
            @NotBlank @Size(max = 255) String company,
            @Size(max = 2048) String logo,
            @NotBlank @Size(max = 255) String title,
            boolean latest) {
    }

    public record SubmitEducationPayload(
            @Size(max = 255) String school,
            @Size(max = 255) String degree,
            @Size(max = 255) String fieldOfStudy,
            @Min(1900) @Max(2100) Integer startYear,
            @Min(1900) @Max(2100) Integer endYear) {
    }

    public record SubmitResultRequest(
            @NotBlank
            @Pattern(regexp = "^[A-Za-z0-9-]{1,255}$", message = "Invalid profile slug")
            String slug,
            @NotBlank
            @Pattern(
                    regexp = "^(FINISHED|FAILED|NOT_FOUND|RATE_LIMITED|BLOCKED|SESSION_REJECTED)$",
                    message = "Invalid submission status")
            String status,
            @Size(max = 500) String error,
            @Size(max = 255) String fullName,
            @Size(max = 2048) String profilePic,
            @Size(max = 4000) String educationSummary,
            @Min(1900) @Max(2100) Integer graduationYear,
            @Size(max = 100) @Valid List<SubmitPositionPayload> positions,
            @Size(max = 50) @Valid List<SubmitEducationPayload> educations) {
    }

    public record CreateInviteRequest(
            @NotBlank(message = "Label is required")
            @Size(max = 100)
            String label,
            @Min(1) @Max(720)
            Integer expiresInHours) {
    }

    public record InviteResponse(
            UUID id,
            String label,
            String inviteCode,
            Instant expiresAt,
            Instant createdAt) {
    }

    public record ActiveInviteSummary(
            UUID id,
            String label,
            Instant expiresAt,
            Instant createdAt) {
    }

    public record WorkerSummaryResponse(
            UUID id,
            String name,
            WorkerStatus status,
            boolean online,
            String lastIp,
            Instant lastSeenAt,
            String activeSlug,
            int todayCount,
            int dailyLimit,
            Instant createdAt) {
    }

    public record LeaseOutcome(
            LeaseJobResponse job,
            boolean dailyLimitReached) {
    }

    public record WorkersOverviewResponse(
            List<WorkerSummaryResponse> workers,
            List<ActiveInviteSummary> invites) {
    }

    public record UpdateWorkerStatusRequest(
            @NotNull WorkerStatus status) {
    }
}
