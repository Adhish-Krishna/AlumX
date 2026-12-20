package com.alumx.linkedindataextractor.api.service;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.alumx.linkedindataextractor.api.dto.SettingsDtos.EditSettingsRequest;
import com.alumx.linkedindataextractor.api.dto.SettingsDtos.SettingsResponse;
import com.alumx.linkedindataextractor.core.domain.Setting;
import com.alumx.linkedindataextractor.core.exception.BadRequestException;
import com.alumx.linkedindataextractor.core.repository.SettingRepository;
import com.alumx.linkedindataextractor.core.settings.SettingKey;
import com.alumx.linkedindataextractor.core.settings.SettingsCacheService;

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
