package psgtech.cse.linkedindataextractor.api.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.validation.Validation;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import psgtech.cse.linkedindataextractor.api.dto.SettingsDtos.EditSettingsRequest;
import psgtech.cse.linkedindataextractor.core.domain.Setting;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.repository.SettingRepository;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;

@ExtendWith(MockitoExtension.class)
class SettingsServiceTest {
    @Mock SettingRepository repository;
    @Mock SettingsCacheService cache;

    @Test
    void validatesAllowlistedSettingAndReloadsCache() {
        var setting = new Setting("inter_request_interval_seconds", "30");
        when(repository.findByName("inter_request_interval_seconds")).thenReturn(Optional.of(setting));
        when(cache.snapshot()).thenReturn(Map.of("inter_request_interval_seconds", "45"));

        var response = new SettingsService(repository, cache).edit(
                new EditSettingsRequest(Map.of("inter_request_interval_seconds", "45")));

        assertThat(setting.getValue()).isEqualTo("45");
        assertThat(response.settings()).containsEntry("inter_request_interval_seconds", "45");
        verify(repository).flush();
        verify(cache).reload();
    }

    @Test
    void rejectsUnknownSettingKeys() {
        var service = new SettingsService(repository, cache);
        assertThatThrownBy(() -> service.edit(new EditSettingsRequest(Map.of("unknown", "1"))))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsOutOfRangeSettingValues() {
        var service = new SettingsService(repository, cache);
        assertThatThrownBy(() -> service.edit(
                new EditSettingsRequest(Map.of("inter_request_interval_seconds", "0"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("between 1 and 86400");
    }

    @Test
    void allowsLongProfileFilterJsonAndBlankClearValue() {
        String filterJson = "{\"logic\":\"AND\",\"conditions\":["
                + "{\"field\":\"SCHOOL\",\"operator\":\"CONTAINS\",\"value\":\"psg\"},"
                + "{\"field\":\"SCHOOL\",\"operator\":\"REGEX\",\"value\":\"tech|college of technology\"},"
                + "{\"field\":\"FIELD_OF_STUDY\",\"operator\":\"REGEX\",\"value\":\"computer science|cse\"},"
                + "{\"field\":\"YEAR\",\"operator\":\"LTE\",\"value\":\"2027\"}"
                + "]}";
        var validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(new EditSettingsRequest(Map.of("profile_filter", filterJson)))).isEmpty();
        assertThat(validator.validate(new EditSettingsRequest(Map.of("profile_filter", "")))).isEmpty();

        var existing = new Setting("profile_filter", filterJson);
        when(repository.findByName("profile_filter")).thenReturn(Optional.of(existing));
        when(cache.snapshot()).thenReturn(Map.of());

        new SettingsService(repository, cache).edit(new EditSettingsRequest(Map.of("profile_filter", "")));

        verify(repository).delete(existing);
        verify(cache).reload();
    }
}
