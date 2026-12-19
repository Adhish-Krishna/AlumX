package psgtech.cse.linkedindataextractor.worker.service;

import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Company;
import psgtech.cse.linkedindataextractor.core.domain.Position;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.CompanyRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;
import psgtech.cse.linkedindataextractor.worker.dto.ScrapeResult;

@Service
public class ScrapeResultService {
    private final AlumniRepository alumniRepository;
    private final CompanyRepository companyRepository;
    private final PositionRepository positionRepository;

    public ScrapeResultService(AlumniRepository alumniRepository, CompanyRepository companyRepository, PositionRepository positionRepository) {
        this.alumniRepository = alumniRepository;
        this.companyRepository = companyRepository;
        this.positionRepository = positionRepository;
    }

    @Transactional
    public void apply(ScrapeResult result) {
        if (result == null || result.username() == null || !result.username().matches("[A-Za-z0-9-]{1,255}"))
            throw new IllegalArgumentException("Invalid scrape result username");
        Alumni alumni = alumniRepository.findById(result.username()).orElseThrow(() -> new IllegalArgumentException("Unknown profile"));
        if (!result.success()) {
            alumni.setError(safeError(result.error()));
            alumni.setStatus(AlumniStatus.FAILED);
            return;
        }
        validateText(result.name(), 255); validateText(result.profilePic(), 2048);
        if (result.profilePic() != null && !result.profilePic().startsWith("https://")) throw new IllegalArgumentException("Invalid profile image URL");
        alumni.setName(result.name()); alumni.setProfilePic(result.profilePic()); alumni.setEducation(result.education());
        alumni.setYear(result.year()); alumni.setFilterMatched(result.filterMatched()); alumni.setError(null);
        if (result.positions() != null) for (ScrapeResult.CompanyResult item : result.positions()) {
            if (item == null || item.company() == null || item.company().isBlank() || item.position() == null || item.position().isBlank())
                throw new IllegalArgumentException("Invalid position data");
            validateText(item.company(), 255); validateText(item.position(), 255);
            if (item.logo() != null && !item.logo().startsWith("https://")) throw new IllegalArgumentException("Invalid company logo URL");
            Company company = companyRepository.save(new Company(item.company(), item.logo()));
            positionRepository.save(new Position(alumni, company, item.position(), item.latest()));
        }
        alumni.setStatus(AlumniStatus.FINISHED);
    }

    private static void validateText(String value, int max) { if (value != null && value.length() > max) throw new IllegalArgumentException("Scraped field exceeds limit"); }
    private static String safeError(String value) { if (value == null || value.isBlank()) return "SCRAPE_FAILED"; return value.replaceAll("[^A-Za-z0-9 _.-]", "").substring(0, Math.min(200, value.replaceAll("[^A-Za-z0-9 _.-]", "").length())); }
}
