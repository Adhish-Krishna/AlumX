package psgtech.cse.linkedindataextractor.worker.dto;

import java.util.List;

public record ScrapeResult(String username, boolean success, String error, String name, String profilePic,
                           String education, Integer year, Boolean filterMatched, List<CompanyResult> positions) {
    public record CompanyResult(String company, String logo, String position, boolean latest) {}
}
