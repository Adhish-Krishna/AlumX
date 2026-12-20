package psgtech.cse.linkedindataextractor.core.filter;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterInput.EducationInput;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterInput.PositionInput;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterCondition;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterField;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterLogic;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterOperator;

/**
 * Evaluates the global ProfileFilter against a submitted worker profile
 * and resolves the graduation year from the matching education entry.
 */
public final class ProfileFilterEvaluator {

    public record EvaluationResult(Boolean matched, Integer year) {
    }

    private ProfileFilterEvaluator() {
    }

    public static EvaluationResult evaluateWithYear(ProfileFilter filter, ProfileFilterInput profile) {
        Integer fallbackYear = profile != null ? profile.graduationYear() : null;
        if (filter == null) {
            return new EvaluationResult(null, fallbackYear);
        }
        if (profile == null || filter.conditions() == null || filter.conditions().isEmpty()) {
            return new EvaluationResult(false, fallbackYear);
        }

        List<EducationInput> educations = profile.educations() != null ? profile.educations() : List.of();
        List<FilterCondition> eduConditions = filter.conditions().stream()
                .filter(c -> isEducationEntryField(c.field()))
                .toList();

        Optional<EducationInput> matchedEdu = findMatchingEducation(educations, eduConditions, filter.logic());
        Integer resolvedYear = matchedEdu
                .map(ProfileFilterEvaluator::entryYear)
                .filter(Objects::nonNull)
                .orElse(fallbackYear);

        boolean matched;
        if (filter.logic() == FilterLogic.OR) {
            matched = filter.conditions().stream().anyMatch(c -> matchesCondition(c, profile, resolvedYear));
        } else {
            boolean eduOk = eduConditions.isEmpty() || matchedEdu.isPresent();
            boolean restOk = filter.conditions().stream()
                    .filter(c -> !isEducationEntryField(c.field()))
                    .allMatch(c -> matchesCondition(c, profile, resolvedYear));
            matched = eduOk && restOk;
        }
        return new EvaluationResult(matched, resolvedYear);
    }

    private static boolean isEducationEntryField(FilterField field) {
        return field == FilterField.SCHOOL || field == FilterField.DEGREE || field == FilterField.FIELD_OF_STUDY;
    }

    private static Optional<EducationInput> findMatchingEducation(
            List<EducationInput> educations,
            List<FilterCondition> eduConditions,
            FilterLogic logic) {
        if (educations.isEmpty() || eduConditions.isEmpty()) {
            return Optional.empty();
        }
        return educations.stream()
                .filter(entry -> logic == FilterLogic.OR
                        ? eduConditions.stream().anyMatch(c -> matchesEducationEntry(c, entry))
                        : eduConditions.stream().allMatch(c -> matchesEducationEntry(c, entry)))
                .findFirst();
    }

    private static boolean matchesEducationEntry(FilterCondition condition, EducationInput entry) {
        String target = condition.value().trim();
        String value = switch (condition.field()) {
            case SCHOOL -> entry.school();
            case DEGREE -> entry.degree();
            case FIELD_OF_STUDY -> entry.fieldOfStudy();
            default -> null;
        };
        return matchesSingleText(value, condition.operator(), target);
    }

    private static Integer entryYear(EducationInput entry) {
        return entry.endYear() != null ? entry.endYear() : entry.startYear();
    }

    private static boolean matchesCondition(FilterCondition condition, ProfileFilterInput profile, Integer resolvedYear) {
        String target = condition.value().trim();
        List<EducationInput> educations = profile.educations() != null ? profile.educations() : List.of();
        List<PositionInput> positions = profile.positions() != null ? profile.positions() : List.of();

        return switch (condition.field()) {
            case SCHOOL -> matchesTextList(
                    educations.stream().map(EducationInput::school).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case DEGREE -> matchesTextList(
                    educations.stream().map(EducationInput::degree).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case FIELD_OF_STUDY -> matchesTextList(
                    educations.stream().map(EducationInput::fieldOfStudy).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case EDUCATION -> matchesSingleText(profile.educationSummary(), condition.operator(), target);
            case COMPANY -> matchesTextList(
                    positions.stream().map(PositionInput::company).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case POSITION -> matchesTextList(
                    positions.stream().map(PositionInput::title).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case NAME -> matchesSingleText(profile.fullName(), condition.operator(), target);
            case YEAR -> matchesNumeric(resolvedYear, condition.operator(), Integer.parseInt(target));
        };
    }

    private static boolean matchesTextList(List<String> values, FilterOperator operator, String target) {
        if (operator == FilterOperator.NOT_CONTAINS) {
            String needle = target.toLowerCase(Locale.ROOT);
            return values.stream().noneMatch(v -> v.toLowerCase(Locale.ROOT).contains(needle));
        }
        return values.stream().anyMatch(v -> matchesSingleText(v, operator, target));
    }

    private static boolean matchesSingleText(String value, FilterOperator operator, String target) {
        if (value == null) {
            return operator == FilterOperator.NOT_CONTAINS;
        }
        String lowerVal = value.toLowerCase(Locale.ROOT);
        String lowerTarget = target.toLowerCase(Locale.ROOT);
        return switch (operator) {
            case CONTAINS -> lowerVal.contains(lowerTarget);
            case NOT_CONTAINS -> !lowerVal.contains(lowerTarget);
            case EQUALS -> lowerVal.equals(lowerTarget);
            case REGEX -> Pattern.compile(target, Pattern.CASE_INSENSITIVE).matcher(value).find();
            default -> false;
        };
    }

    private static boolean matchesNumeric(Integer value, FilterOperator operator, int target) {
        if (value == null) {
            return false;
        }
        return switch (operator) {
            case LTE -> value <= target;
            case GTE -> value >= target;
            case LT -> value < target;
            case GT -> value > target;
            case EQ -> value == target;
            default -> false;
        };
    }
}
