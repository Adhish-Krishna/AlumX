package psgtech.cse.linkedindataextractor.processor.model;

import java.util.List;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationEntry;

/**
 * Normalized profile data extracted from LinkedIn Voyager responses.
 */
public record ExtractedProfile(
        String publicIdentifier,
        String profileUrn,
        String fullName,
        String profilePic,
        String educationSummary,
        Integer graduationYear,
        Boolean filterMatched,
        List<ExtractedPosition> positions,
        List<EducationEntry> educations) {

    public record ExtractedPosition(
            String company,
            String logo,
            String title,
            boolean latest) {
    }
}
