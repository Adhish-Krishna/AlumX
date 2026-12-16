package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record SetupRequest(
            @NotBlank(message = "Username is required")
            @Pattern(regexp = "^[A-Za-z0-9_.-]{3,64}$", message = "Username must be 3-64 alphanumeric, _, ., or - characters")
            String userName,

            @NotBlank(message = "Password is required")
            @Size(min = 10, max = 128, message = "Password must be 10-128 characters")
            @Pattern(
                    regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                    message = "Password must contain at least one letter and one digit")
            String password) {
    }

    public record LoginRequest(
            @NotBlank(message = "Username is required")
            @Pattern(regexp = "^[A-Za-z0-9_.-]{3,64}$", message = "Username must be 3-64 alphanumeric, _, ., or - characters")
            String userName,

            @NotBlank(message = "Password is required")
            @Size(max = 128, message = "Password must be at most 128 characters")
            String password) {
    }

    public record AuthResponse(String username, String message) {
    }
}
