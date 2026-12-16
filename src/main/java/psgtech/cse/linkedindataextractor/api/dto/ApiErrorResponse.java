package psgtech.cse.linkedindataextractor.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
        String error,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp) {

    public static ApiErrorResponse of(String error, String message) {
        return new ApiErrorResponse(error, message, null, Instant.now());
    }

    public static ApiErrorResponse validation(String message, Map<String, String> fieldErrors) {
        return new ApiErrorResponse("VALIDATION_ERROR", message, fieldErrors, Instant.now());
    }
}
