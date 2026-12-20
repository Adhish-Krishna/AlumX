package com.alumx.linkedindataextractor.api.service;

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
import com.alumx.linkedindataextractor.api.dto.SettingsDtos.EditSettingsRequest;
import com.alumx.linkedindataextractor.core.domain.Setting;
import com.alumx.linkedindataextractor.core.exception.BadRequestException;
import com.alumx.linkedindataextractor.core.repository.SettingRepository;
import com.alumx.linkedindataextractor.core.settings.SettingsCacheService;

@ExtendWith(MockitoExtension.class)
class SettingsServiceTest {
    @Mock SettingRepository repository;
    @Mock SettingsCacheService cache;

    @Test
    void validatesAllowlistedSettingAndReloadsCache() {
        var setting = new Setting("worker_lease_timeout_seconds", "300");
        when(repository.findByName("worker_lease_timeout_seconds")).thenReturn(Optional.of(setting));
        when(cache.snapshot()).thenReturn(Map.of("worker_lease_timeout_seconds", "180"));

        var response = new SettingsService(repository, cache).edit(
                new EditSettingsRequest(Map.of("worker_lease_timeout_seconds", "180")));

        assertThat(setting.getValue()).isEqualTo("180");
        assertThat(response.settings()).containsEntry("worker_lease_timeout_seconds", "180");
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
                new EditSettingsRequest(Map.of("worker_lease_timeout_seconds", "5"))))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("between 30 and 3600");
    }

    @Test
    void allowsLongProfileFilterJsonAndBlankClearValue() {
        String filterJson = "{\"logic\":\"AND\",\"conditions\":["
                + "{\"field\":\"SCHOOL\",\"operator\":\"CONTAINS\",\"value\":\"acme\"},"
                + "{\"field\":\"SCHOOL\",\"operator\":\"REGEX\",\"value\":\"tech|college of technology\"},"
                + "{\"field\":\"FIELD_OF_STUDY\",\"operator\":\"REGEX\",\"value\":\"software|engineering\"},"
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
