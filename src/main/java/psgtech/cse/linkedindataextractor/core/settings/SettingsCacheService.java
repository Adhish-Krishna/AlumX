package psgtech.cse.linkedindataextractor.core.settings;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import psgtech.cse.linkedindataextractor.core.domain.Setting;
import psgtech.cse.linkedindataextractor.core.repository.SettingRepository;

/**
 * In-memory cache of dynamic operational settings, reloaded on startup and on PUT /settings/edit.
 */
@Service
public class SettingsCacheService {

    private final SettingRepository settingRepository;
    private final ConcurrentHashMap<String, String> cache = new ConcurrentHashMap<>();

    public SettingsCacheService(SettingRepository settingRepository) {
        this.settingRepository = settingRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        reload();
    }

    public void reload() {
        Map<String, String> fresh = new ConcurrentHashMap<>();
        for (SettingKey key : SettingKey.values()) {
            fresh.put(key.getKeyName(), key.getDefaultValue());
        }
        for (Setting setting : settingRepository.findAll()) {
            fresh.put(setting.getName(), setting.getValue());
        }
        cache.clear();
        cache.putAll(fresh);
    }

    public int getWorkerLeaseTimeoutSeconds() {
        String raw = cache.getOrDefault(
                SettingKey.WORKER_LEASE_TIMEOUT_SECONDS.getKeyName(),
                SettingKey.WORKER_LEASE_TIMEOUT_SECONDS.getDefaultValue());
        return SettingKey.WORKER_LEASE_TIMEOUT_SECONDS.parseAndValidate(raw);
    }

    public int getWorkerSameIpCooldownSeconds() {
        String raw = cache.getOrDefault(
                SettingKey.WORKER_SAME_IP_COOLDOWN_SECONDS.getKeyName(),
                SettingKey.WORKER_SAME_IP_COOLDOWN_SECONDS.getDefaultValue());
        return SettingKey.WORKER_SAME_IP_COOLDOWN_SECONDS.parseAndValidate(raw);
    }

    public int getWorkerDailyLimit() {
        String raw = cache.getOrDefault(
                SettingKey.WORKER_DAILY_LIMIT.getKeyName(),
                SettingKey.WORKER_DAILY_LIMIT.getDefaultValue());
        return SettingKey.WORKER_DAILY_LIMIT.parseAndValidate(raw);
    }

    public int getMaxProfileRetries() {
        String raw = cache.getOrDefault(
                SettingKey.MAX_PROFILE_RETRIES.getKeyName(),
                SettingKey.MAX_PROFILE_RETRIES.getDefaultValue());
        return SettingKey.MAX_PROFILE_RETRIES.parseAndValidate(raw);
    }

    public Optional<ProfileFilter> getProfileFilter() {
        String raw = cache.getOrDefault(
                SettingKey.PROFILE_FILTER.getKeyName(),
                SettingKey.PROFILE_FILTER.getDefaultValue());
        return ProfileFilter.parseOptional(raw);
    }

    public Map<String, String> snapshot() {
        if (cache.isEmpty()) {
            reload();
        }
        return Collections.unmodifiableMap(cache);
    }
}
