package psgtech.cse.linkedindataextractor.processor.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterCondition;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterField;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterLogic;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter.FilterOperator;
import psgtech.cse.linkedindataextractor.core.settings.SettingKey;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationEntry;

class ProfileFilterEvaluatorTest {

    private final ExtractedProfile sample = new ExtractedProfile(
            "ada",
            "urn:1",
            "Ada Lovelace",
            "https://media.licdn.com/pic.jpg",
            "B.E. - Computer Science, PSG College of Technology (2020-2024)",
            2024,
            null,
            List.of(new ExtractedPosition("Acme Corp", null, "Software Engineer", true)),
            List.of(new EducationEntry("PSG College of Technology", "B.E.", "Computer Science", 2020, 2024)));

    @Test
    void returnsNullWhenNoFilterConfigured() {
        assertThat(ProfileFilterEvaluator.evaluate(null, sample)).isNull();
        assertThat(ProfileFilter.parseOptional("")).isEmpty();
        SettingKey.PROFILE_FILTER.validate("");
    }

    @Test
    void evaluatesAndConditionsIncludingYearThreshold() {
        ProfileFilter filter = new ProfileFilter(FilterLogic.AND, List.of(
                new FilterCondition(FilterField.SCHOOL, FilterOperator.CONTAINS, "psg"),
                new FilterCondition(FilterField.FIELD_OF_STUDY, FilterOperator.REGEX, "computer science|cse"),
                new FilterCondition(FilterField.YEAR, FilterOperator.LTE, "2027")));

        assertThat(ProfileFilterEvaluator.evaluate(filter, sample)).isTrue();

        ExtractedProfile newerGrad = new ExtractedProfile(
                "bob", "urn:2", "Bob", null, "PSG", 2028, null, List.of(),
                List.of(new EducationEntry("PSG College of Technology", "B.E.", "CSE", 2024, 2028)));
        assertThat(ProfileFilterEvaluator.evaluate(filter, newerGrad)).isFalse();
    }

    @Test
    void evaluatesOrConditionsAndNotContains() {
        ProfileFilter orFilter = new ProfileFilter(FilterLogic.OR, List.of(
                new FilterCondition(FilterField.COMPANY, FilterOperator.EQUALS, "Google"),
                new FilterCondition(FilterField.POSITION, FilterOperator.CONTAINS, "engineer")));
        assertThat(ProfileFilterEvaluator.evaluate(orFilter, sample)).isTrue();

        ProfileFilter excludeFilter = new ProfileFilter(FilterLogic.AND, List.of(
                new FilterCondition(FilterField.SCHOOL, FilterOperator.NOT_CONTAINS, "stanford")));
        assertThat(ProfileFilterEvaluator.evaluate(excludeFilter, sample)).isTrue();
    }

    @Test
    void rejectsInvalidRegexAndMismatchedOperatorTypes() {
        assertThatThrownBy(() -> SettingKey.PROFILE_FILTER.validate(
                "{\"logic\":\"AND\",\"conditions\":[{\"field\":\"SCHOOL\",\"operator\":\"REGEX\",\"value\":\"[\"}]}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid regex");

        assertThatThrownBy(() -> SettingKey.PROFILE_FILTER.validate(
                "{\"logic\":\"AND\",\"conditions\":[{\"field\":\"YEAR\",\"operator\":\"CONTAINS\",\"value\":\"2024\"}]}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not valid for field YEAR");
    }

    @Test
    void usesMatchedEducationEntryYearInsteadOfFirstEducationYear() {
        ExtractedProfile multiEdu = new ExtractedProfile(
                "carol", "urn:3", "Carol", null,
                "MS - CS, Stanford (2026-2028) | B.E. - CSE, PSG College of Technology (2018-2022)",
                2028,
                null,
                List.of(),
                List.of(
                        new EducationEntry("Stanford University", "MS", "Computer Science", 2026, 2028),
                        new EducationEntry("PSG College of Technology", "B.E.", "Computer Science", 2018, 2022)));

        ProfileFilter filter = new ProfileFilter(FilterLogic.AND, List.of(
                new FilterCondition(FilterField.SCHOOL, FilterOperator.CONTAINS, "psg"),
                new FilterCondition(FilterField.FIELD_OF_STUDY, FilterOperator.REGEX, "computer science|cse"),
                new FilterCondition(FilterField.YEAR, FilterOperator.LTE, "2027")));

        ProfileFilterEvaluator.EvaluationResult result = ProfileFilterEvaluator.evaluateWithYear(filter, multiEdu);
        assertThat(result.matched()).isTrue();
        assertThat(result.year()).isEqualTo(2022);
    }
}
