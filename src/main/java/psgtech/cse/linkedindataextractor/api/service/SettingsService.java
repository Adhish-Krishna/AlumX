package psgtech.cse.linkedindataextractor.api.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.SettingsDtos.EditSettingsRequest;
import psgtech.cse.linkedindataextractor.api.dto.SettingsDtos.SettingsResponse;
import psgtech.cse.linkedindataextractor.core.domain.Setting;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.repository.SettingRepository;
import psgtech.cse.linkedindataextractor.core.settings.SettingKey;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;

@Service
public class SettingsService {
    private final SettingRepository settings;
    private final SettingsCacheService cache;

    public SettingsService(SettingRepository settings, SettingsCacheService cache) {
        this.settings = settings;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public SettingsResponse get() {
        return new SettingsResponse(new LinkedHashMap<>(cache.snapshot()));
    }

    @Transactional
    public SettingsResponse edit(EditSettingsRequest request) {
        for (Map.Entry<String, String> entry : request.settings().entrySet()) {
            SettingKey key = SettingKey.fromKeyName(entry.getKey())
                    .orElseThrow(() -> new BadRequestException("UNKNOWN_SETTING", "Unknown setting key: " + entry.getKey()));
            try {
                key.validate(entry.getValue());
            } catch (IllegalArgumentException ex) {
                throw new BadRequestException("INVALID_SETTING", ex.getMessage());
            }
        }
        request.settings().forEach((name, value) -> {
            if (SettingKey.PROFILE_FILTER.getKeyName().equals(name) && (value == null || value.isBlank())) {
                settings.findByName(name).ifPresent(settings::delete);
                return;
            }
            settings.findByName(name)
                    .ifPresentOrElse(existing -> existing.setValue(value.trim()),
                            () -> settings.save(new Setting(name, value.trim())));
        });
        settings.flush();
        cache.reload();
        return get();
    }
}
