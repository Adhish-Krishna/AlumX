package psgtech.cse.linkedindataextractor.api.dto;

import java.time.Instant;
import java.util.UUID;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(
            UUID id,
            UUID accountId,
            String accountName,
            String type,
            String message,
            boolean read,
            Instant createdAt) {
    }
}
