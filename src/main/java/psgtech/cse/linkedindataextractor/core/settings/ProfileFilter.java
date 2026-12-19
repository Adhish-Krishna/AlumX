package psgtech.cse.linkedindataextractor.core.settings;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * Single global profile filter configuration stored as JSON under SettingKey.PROFILE_FILTER.
 */
public record ProfileFilter(FilterLogic logic, List<FilterCondition> conditions) {

    private static final int MAX_CONDITIONS = 25;
    private static final int MAX_VALUE_LENGTH = 200;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public enum FilterLogic {
        AND,
        OR
    }

    public enum FilterField {
        SCHOOL(false),
        DEGREE(false),
        FIELD_OF_STUDY(false),
        EDUCATION(false),
        COMPANY(false),
        POSITION(false),
        NAME(false),
        YEAR(true);

        private final boolean numeric;

        FilterField(boolean numeric) {
            this.numeric = numeric;
        }

        public boolean isNumeric() {
            return numeric;
        }

        public static FilterField parse(String raw) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("Filter condition field must not be blank");
            }
            try {
                return FilterField.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unknown filter field: " + raw);
            }
        }
    }

    public enum FilterOperator {
        CONTAINS(false),
        NOT_CONTAINS(false),
        EQUALS(false),
        REGEX(false),
        LTE(true),
        GTE(true),
        LT(true),
        GT(true),
        EQ(true);

        private final boolean numeric;

        FilterOperator(boolean numeric) {
            this.numeric = numeric;
        }

        public boolean isNumeric() {
            return numeric;
        }

        public static FilterOperator parse(String raw) {
            if (raw == null || raw.isBlank()) {
                throw new IllegalArgumentException("Filter condition operator must not be blank");
            }
            try {
                return FilterOperator.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Unknown filter operator: " + raw);
            }
        }
    }

    public record FilterCondition(FilterField field, FilterOperator operator, String value) {
    }

    public static Optional<ProfileFilter> parseOptional(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(parseAndValidate(rawJson));
    }

    public static ProfileFilter parseAndValidate(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new IllegalArgumentException("Filter JSON must not be blank");
        }
        ProfileFilter parsed;
        try {
            parsed = MAPPER.readValue(rawJson.trim(), ProfileFilter.class);
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Setting 'profile_filter' must be valid JSON");
        }
        if (parsed == null || parsed.logic() == null) {
            throw new IllegalArgumentException("Filter 'logic' must be AND or OR");
        }
        if (parsed.conditions() == null || parsed.conditions().isEmpty()) {
            throw new IllegalArgumentException("Filter must contain at least one condition");
        }
        if (parsed.conditions().size() > MAX_CONDITIONS) {
            throw new IllegalArgumentException("Filter must contain at most " + MAX_CONDITIONS + " conditions");
        }
        for (FilterCondition condition : parsed.conditions()) {
            if (condition == null) {
                throw new IllegalArgumentException("Filter condition must not be null");
            }
            if (condition.field() == null) {
                throw new IllegalArgumentException("Filter condition 'field' is required");
            }
            if (condition.operator() == null) {
                throw new IllegalArgumentException("Filter condition 'operator' is required");
            }
            if (condition.value() == null || condition.value().isBlank()) {
                throw new IllegalArgumentException("Filter condition 'value' must not be blank");
            }
            String trimmed = condition.value().trim();
            if (trimmed.length() > MAX_VALUE_LENGTH) {
                throw new IllegalArgumentException("Filter condition value exceeds " + MAX_VALUE_LENGTH + " characters");
            }
            if (condition.field().isNumeric() != condition.operator().isNumeric()) {
                throw new IllegalArgumentException(
                        "Operator " + condition.operator() + " is not valid for field " + condition.field());
            }
            if (condition.field().isNumeric()) {
                try {
                    Integer.parseInt(trimmed);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Year filter value must be an integer: " + trimmed);
                }
            } else if (condition.operator() == FilterOperator.REGEX) {
                try {
                    Pattern.compile(trimmed, Pattern.CASE_INSENSITIVE);
                } catch (PatternSyntaxException ex) {
                    throw new IllegalArgumentException("Invalid regex pattern in filter: " + trimmed);
                }
            }
        }
        return parsed;
    }
}
