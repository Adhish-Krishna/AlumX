package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;
import psgtech.cse.linkedindataextractor.api.validation.PrintableAscii;
import psgtech.cse.linkedindataextractor.api.validation.ValidLinkedInCookie;
import psgtech.cse.linkedindataextractor.core.domain.RateLimitInterval;

public final class AccountDtos {

    private AccountDtos() {
    }

    public record AddAccountRequest(
            @NotBlank(message = "Account name is required")
            @Size(max = 100, message = "Account name must be at most 100 characters")
            @PrintableAscii
            String name,

            @NotBlank(message = "Cookie is required")
            @ValidLinkedInCookie
            String cookie,

            @NotBlank(message = "User-Agent is required")
            @Size(max = 1000, message = "User-Agent must be at most 1000 characters")
            @PrintableAscii
            String userAgent,

            @NotNull(message = "Rate limit is required")
            @Min(value = 1, message = "Rate limit must be at least 1")
            @Max(value = 100000, message = "Rate limit must not exceed 100000")
            Integer rateLimit,

            @NotNull(message = "Interval is required")
            RateLimitInterval interval) {
    }

    public record EditAccountRequest(
            @NotNull(message = "Account id is required")
            UUID id,

            @NotBlank(message = "Account name is required")
            @Size(max = 100, message = "Account name must be at most 100 characters")
            @PrintableAscii
            String name,

            @ValidLinkedInCookie
            String cookie,

            @NotBlank(message = "User-Agent is required")
            @Size(max = 1000, message = "User-Agent must be at most 1000 characters")
            @PrintableAscii
            String userAgent,

            @NotNull(message = "Rate limit is required")
            @Min(value = 1, message = "Rate limit must be at least 1")
            @Max(value = 100000, message = "Rate limit must not exceed 100000")
            Integer rateLimit,

            @NotNull(message = "Interval is required")
            RateLimitInterval interval) {
    }

    public record AccountResponse(
            UUID id,
            String name,
            Integer rateLimit,
            RateLimitInterval interval,
            boolean blocked,
            int consecutiveErrors,
            Instant blockedAt,
            String blockedReason,
            Instant createdAt,
            Instant updatedAt) {
    }
}
