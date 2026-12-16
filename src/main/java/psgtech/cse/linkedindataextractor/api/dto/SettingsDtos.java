package psgtech.cse.linkedindataextractor.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.Map;

public final class SettingsDtos {

    private SettingsDtos() {
    }

    public record EditSettingsRequest(
            @NotEmpty(message = "Settings map must not be empty")
            @Size(max = 50, message = "Too many settings keys")
            Map<@NotBlank(message = "Setting key must not be blank") @Size(max = 100) String,
                    @NotBlank(message = "Setting value must not be blank") @Size(max = 100) String> settings) {
    }

    public record SettingsResponse(Map<String, String> settings) {
    }
}
