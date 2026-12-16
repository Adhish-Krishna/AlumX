package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import psgtech.cse.linkedindataextractor.api.validation.PrintableAscii;

public final class RoutingDtos {

    private RoutingDtos() {
    }

    public record RoutingChainItemRequest(
            @NotNull(message = "Account id is required")
            UUID accountId,

            @NotNull(message = "Position is required")
            @Min(value = 0, message = "Position must be >= 0")
            @Max(value = 1000, message = "Position must be <= 1000")
            Integer position) {
    }

    public record CreateRoutingRequest(
            @NotBlank(message = "Routing name is required")
            @Size(max = 100, message = "Routing name must be at most 100 characters")
            @PrintableAscii
            String name,

            @NotEmpty(message = "Fallback chain must contain at least one account")
            @Size(max = 100, message = "Fallback chain cannot exceed 100 accounts")
            List<@Valid RoutingChainItemRequest> chain) {
    }

    public record EditRoutingRequest(
            @NotNull(message = "Routing id is required")
            UUID id,

            @NotBlank(message = "Routing name is required")
            @Size(max = 100, message = "Routing name must be at most 100 characters")
            @PrintableAscii
            String name,

            @NotEmpty(message = "Fallback chain must contain at least one account")
            @Size(max = 100, message = "Fallback chain cannot exceed 100 accounts")
            List<@Valid RoutingChainItemRequest> chain) {
    }

    public record RoutingChainItemResponse(
            UUID accountId,
            String accountName,
            Integer position) {
    }

    public record RoutingResponse(
            UUID id,
            String name,
            List<RoutingChainItemResponse> chain,
            Instant createdAt,
            Instant updatedAt) {
    }
}
