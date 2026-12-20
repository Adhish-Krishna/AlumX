package psgtech.cse.linkedindataextractor.core.filter;

import java.util.List;

public record ProfileFilterInput(
        String fullName,
        String educationSummary,
        Integer graduationYear,
        List<PositionInput> positions,
        List<EducationInput> educations) {

    public record PositionInput(String company, String title) {
    }

    public record EducationInput(
            String school,
            String degree,
            String fieldOfStudy,
            Integer startYear,
            Integer endYear) {
    }
}
