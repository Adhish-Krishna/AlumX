package psgtech.cse.linkedindataextractor.core.settings;

import java.util.Arrays;
import java.util.Optional;

/**
 * Allowlisted dynamic settings keys and their validation rules.
 */
public enum SettingKey {

    WORKER_LEASE_TIMEOUT_SECONDS("worker_lease_timeout_seconds", 30, 3600, "300"),
    WORKER_SAME_IP_COOLDOWN_SECONDS("worker_same_ip_cooldown_seconds", 0, 600, "10"),
    WORKER_DAILY_LIMIT("worker_daily_limit", 1, 500, "30"),
    MAX_PROFILE_RETRIES("max_profile_retries", 0, 100, "1"),
    PROFILE_FILTER("profile_filter", 0, 0, "");

    private final String keyName;
    private final int minValue;
    private final int maxValue;
    private final String defaultValue;

    SettingKey(String keyName, int minValue, int maxValue, String defaultValue) {
        this.keyName = keyName;
        this.minValue = minValue;
        this.maxValue = maxValue;
        this.defaultValue = defaultValue;
    }

    public String getKeyName() {
        return keyName;
    }

    public int getMinValue() {
        return minValue;
    }

    public int getMaxValue() {
        return maxValue;
    }

    public String getDefaultValue() {
        return defaultValue;
    }

    public static Optional<SettingKey> fromKeyName(String keyName) {
        if (keyName == null) {
            return Optional.empty();
        }
        return Arrays.stream(values())
                .filter(k -> k.keyName.equals(keyName))
                .findFirst();
    }

    public void validate(String rawValue) {
        if (this == PROFILE_FILTER) {
            if (rawValue == null || rawValue.isBlank()) {
                return;
            }
            ProfileFilter.parseAndValidate(rawValue);
            return;
        }
        parseAndValidate(rawValue);
    }

    public int parseAndValidate(String rawValue) {
        if (this == PROFILE_FILTER) {
            throw new IllegalArgumentException("Setting '" + keyName + "' is not an integer setting");
        }
        if (rawValue == null || rawValue.isBlank()) {
            throw new IllegalArgumentException("Value for setting '" + keyName + "' must not be blank");
        }
        int parsed;
        try {
            parsed = Integer.parseInt(rawValue.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Setting '" + keyName + "' must be an integer");
        }
        if (parsed < minValue || parsed > maxValue) {
            throw new IllegalArgumentException(
                    "Setting '" + keyName + "' must be between " + minValue + " and " + maxValue);
        }
        return parsed;
    }
}
