package psgtech.cse.linkedindataextractor.processor.voyager;

import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationEntry;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationSummary;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.TopCard;

class VoyagerNormalizerAndExtractorTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void normalizerResolvesCyclicGraphWithoutInfiniteLoop() throws Exception {
        Map<String, Object> payload = loadFixture("fixtures/normalized_cyclic.json");
        Map<String, Object> resolved = VoyagerNormalizer.resolve(payload);

        assertThat(resolved).isNotEmpty();
        assertThat(VoyagerNormalizer.buildIndex(payload)).isNotEmpty();
    }

    @Test
    void extractsDenseAndSparseProfileViewFixtures() throws Exception {
        Map<String, Object> dense = loadFixture("fixtures/profileview_dense.json");
        TopCard topCard = VoyagerExtractor.extractTopCardFromProfileView(dense, "fallback-slug");
        List<ExtractedPosition> positions = VoyagerExtractor.extractProfileViewPositions(dense);
        List<EducationEntry> educations = VoyagerExtractor.extractProfileViewEducations(dense);

        assertThat(topCard.fullName()).isNotBlank();
        assertThat(positions).isNotEmpty();
        assertThat(educations).isNotEmpty();

        Map<String, Object> sparse = loadFixture("fixtures/profileview_sparse.json");
        TopCard sparseTop = VoyagerExtractor.extractTopCardFromProfileView(sparse, "sparse-slug");
        assertThat(sparseTop.publicIdentifier()).isNotBlank();
    }

    @Test
    void detectsPsgCseAndGraduationYearFromEducationEntries() {
        List<EducationEntry> entries = List.of(
                new EducationEntry("PSG College of Technology", "B.E.", "Computer Science and Engineering", 2020, 2024),
                new EducationEntry("Some High School", "HSC", "Science", 2018, 2020));

        EducationSummary summary = VoyagerExtractor.summarizeEducation(entries);
        assertThat(summary.psgCse()).isTrue();
        assertThat(summary.graduationYear()).isEqualTo(2024);
        assertThat(summary.summary()).contains("PSG College of Technology");

        EducationSummary nonPsg = VoyagerExtractor.summarizeEducation(List.of(
                new EducationEntry("Other University", "B.Tech", "Information Technology", 2019, 2023)));
        assertThat(nonPsg.psgCse()).isFalse();
        assertThat(nonPsg.graduationYear()).isEqualTo(2023);
    }

    private Map<String, Object> loadFixture(String path) throws Exception {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream(path)) {
            assertThat(is).as("Fixture %s must exist", path).isNotNull();
            return mapper.readValue(is, new TypeReference<>() {});
        }
    }
}
