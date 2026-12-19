package psgtech.cse.linkedindataextractor.processor.service;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterCondition;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterField;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterLogic;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterOperator;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationEntry;

/**
 * Evaluates the single global ProfileFilter against a freshly extracted profile
 * and resolves the graduation year from the education entry matching the filter.
 */
public final class ProfileFilterEvaluator {

    public record EvaluationResult(Boolean matched, Integer year) {
    }

    private ProfileFilterEvaluator() {
    }

    public static Boolean evaluate(ProfileFilter filter, ExtractedProfile profile) {
        return evaluateWithYear(filter, profile).matched();
    }

    public static EvaluationResult evaluateWithYear(ProfileFilter filter, ExtractedProfile profile) {
        Integer fallbackYear = profile != null ? profile.graduationYear() : null;
        if (filter == null) {
            return new EvaluationResult(null, fallbackYear);
        }
        if (profile == null || filter.conditions() == null || filter.conditions().isEmpty()) {
            return new EvaluationResult(false, fallbackYear);
        }

        List<EducationEntry> educations = profile.educations() != null ? profile.educations() : List.of();
        List<FilterCondition> eduConditions = filter.conditions().stream()
                .filter(c -> isEducationEntryField(c.field()))
                .toList();

        Optional<EducationEntry> matchedEdu = findMatchingEducation(educations, eduConditions, filter.logic());
        Integer resolvedYear = matchedEdu
                .map(ProfileFilterEvaluator::entryYear)
                .filter(Objects::nonNull)
                .orElse(fallbackYear);

        boolean matched;
        if (filter.logic() == FilterLogic.OR) {
            matched = filter.conditions().stream().anyMatch(c -> matchesCondition(c, profile, resolvedYear));
        } else {
            // For AND, require a single education entry to satisfy all education-entry conditions when any exist.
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

    private static Optional<EducationEntry> findMatchingEducation(
            List<EducationEntry> educations,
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

    private static boolean matchesEducationEntry(FilterCondition condition, EducationEntry entry) {
        String target = condition.value().trim();
        String value = switch (condition.field()) {
            case SCHOOL -> entry.school();
            case DEGREE -> entry.degree();
            case FIELD_OF_STUDY -> entry.fieldOfStudy();
            default -> null;
        };
        return matchesSingleText(value, condition.operator(), target);
    }

    private static Integer entryYear(EducationEntry entry) {
        return entry.endYear() != null ? entry.endYear() : entry.startYear();
    }

    private static boolean matchesCondition(FilterCondition condition, ExtractedProfile profile, Integer resolvedYear) {
        String target = condition.value().trim();
        List<EducationEntry> educations = profile.educations() != null ? profile.educations() : List.of();
        List<ExtractedPosition> positions = profile.positions() != null ? profile.positions() : List.of();

        return switch (condition.field()) {
            case SCHOOL -> matchesTextList(
                    educations.stream().map(EducationEntry::school).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case DEGREE -> matchesTextList(
                    educations.stream().map(EducationEntry::degree).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case FIELD_OF_STUDY -> matchesTextList(
                    educations.stream().map(EducationEntry::fieldOfStudy).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case EDUCATION -> matchesSingleText(profile.educationSummary(), condition.operator(), target);
            case COMPANY -> matchesTextList(
                    positions.stream().map(ExtractedPosition::company).filter(Objects::nonNull).toList(),
                    condition.operator(), target);
            case POSITION -> matchesTextList(
                    positions.stream().map(ExtractedPosition::title).filter(Objects::nonNull).toList(),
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
