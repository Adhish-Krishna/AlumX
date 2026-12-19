package psgtech.cse.linkedindataextractor.api.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.AdminProfileCounts;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.AdminProfileListResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.BulkRetryRequest;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.DetailedProfileResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PositionItem;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PublicAlumniProfileResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.UpdateFilterRequest;
import psgtech.cse.linkedindataextractor.api.validation.CsvSanitizer;
import psgtech.cse.linkedindataextractor.api.validation.LinkedInUrlValidator;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Note;
import psgtech.cse.linkedindataextractor.core.domain.OutboxEvent;
import psgtech.cse.linkedindataextractor.core.domain.OutboxStatus;
import psgtech.cse.linkedindataextractor.core.domain.Position;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.exception.ConflictException;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.NoteRepository;
import psgtech.cse.linkedindataextractor.core.repository.OutboxEventRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;

@Service
public class ProfileService {

    private final AlumniRepository alumniRepository;
    private final PositionRepository positionRepository;
    private final NoteRepository noteRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final int maxPageLimit;
    private final int defaultPageLimit;
    private final int maxBulkRetrySize;

    public ProfileService(
            AlumniRepository alumniRepository,
            PositionRepository positionRepository,
            NoteRepository noteRepository,
            OutboxEventRepository outboxEventRepository,
            @Value("${app.profile.max-page-limit:100}") int maxPageLimit,
            @Value("${app.profile.default-page-limit:25}") int defaultPageLimit,
            @Value("${app.profile.max-bulk-retry-size:500}") int maxBulkRetrySize) {
        this.alumniRepository = alumniRepository;
        this.positionRepository = positionRepository;
        this.noteRepository = noteRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.maxPageLimit = maxPageLimit;
        this.defaultPageLimit = defaultPageLimit;
        this.maxBulkRetrySize = maxBulkRetrySize;
    }

    @Transactional(readOnly = true)
    public PublicProfilePageResponse listPublicProfiles(Integer limit, Integer page, Boolean matched) {
        int resolvedLimit = limit == null ? defaultPageLimit : limit;
        int resolvedPage = page == null ? 0 : page;
        if (resolvedLimit < 1 || resolvedLimit > maxPageLimit) {
            throw new BadRequestException(
                    "INVALID_PAGINATION",
                    "limit must be between 1 and " + maxPageLimit);
        }
        if (resolvedPage < 0) {
            throw new BadRequestException("INVALID_PAGINATION", "page must be >= 0");
        }

        PageRequest pageable = PageRequest.of(resolvedPage, resolvedLimit);
        Page<Alumni> alumniPage = matched == null
                ? alumniRepository.findByStatusOrderByCreatedAtDesc(AlumniStatus.FINISHED, pageable)
                : alumniRepository.findByStatusAndFilterMatchedOrderByCreatedAtDesc(
                        AlumniStatus.FINISHED, matched, pageable);
        List<Alumni> alumniList = alumniPage.getContent();
        if (alumniList.isEmpty()) {
            return new PublicProfilePageResponse(
                    List.of(), resolvedPage, resolvedLimit, alumniPage.getTotalElements(), alumniPage.hasNext());
        }

        List<String> slugs = alumniList.stream().map(Alumni::getUrl).toList();
        Map<String, List<Position>> positionsBySlug = positionRepository
                .findByAlumniUrlInOrderByCreatedAtDesc(slugs)
                .stream()
                .collect(Collectors.groupingBy(p -> p.getAlumni().getUrl()));

        Map<String, List<String>> notesBySlug = new HashMap<>();
        for (Note note : noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(slugs)) {
            notesBySlug.computeIfAbsent(note.getAlumni().getUrl(), k -> new ArrayList<>()).add(note.getNote());
        }

        List<PublicAlumniProfileResponse> items = alumniList.stream().map(a -> {
            Position latestPos = resolveLatestPosition(positionsBySlug.getOrDefault(a.getUrl(), List.of()));
            String latestCompany = latestPos != null ? latestPos.getCompany().getName() : null;
            String latestTitle = latestPos != null ? latestPos.getPosition() : null;
            return new PublicAlumniProfileResponse(
                    a.getName(),
                    allowHttpsOnly(a.getProfilePic()),
                    latestCompany,
                    latestTitle,
                    a.getEducation(),
                    a.getFilterMatched(),
                    a.getYear(),
                    a.getFullLinkedInUrl(),
                    notesBySlug.getOrDefault(a.getUrl(), List.of()));
        }).toList();

        return new PublicProfilePageResponse(
                items, resolvedPage, resolvedLimit, alumniPage.getTotalElements(), alumniPage.hasNext());
    }

    @Transactional
    public void deleteProfile(String rawId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));

        if (alumni.getStatus() == AlumniStatus.PROCESSING) {
            throw new ConflictException(
                    "PROFILE_PROCESSING",
                    "Wait for this lookup to finish before deleting.");
        }

        outboxEventRepository.deleteByAggregateTypeAndAggregateId("ALUMNI", slug);
        alumniRepository.delete(alumni);
    }

    @Transactional(readOnly = true)
    public AdminProfileListResponse listAdminProfiles() {
        List<Alumni> alumniList = alumniRepository.findAll();
        if (alumniList.isEmpty()) {
            return new AdminProfileListResponse(
                    List.of(),
                    new AdminProfileCounts(0, 0, 0, 0, 0, 0, 0));
        }

        List<String> slugs = alumniList.stream().map(Alumni::getUrl).toList();
        Map<String, List<PositionItem>> positionsBySlug = positionRepository
                .findByAlumniUrlInOrderByCreatedAtDesc(slugs)
                .stream()
                .collect(Collectors.groupingBy(
                        p -> p.getAlumni().getUrl(),
                        Collectors.mapping(
                                p -> new PositionItem(
                                        p.getCompany().getName(),
                                        allowHttpsOnly(p.getCompany().getLogo()),
                                        p.getPosition(),
                                        p.isLatest()),
                                Collectors.toList())));

        Map<String, List<String>> notesBySlug = new HashMap<>();
        for (Note note : noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(slugs)) {
            notesBySlug.computeIfAbsent(note.getAlumni().getUrl(), k -> new ArrayList<>()).add(note.getNote());
        }

        long scheduled = 0;
        long pending = 0;
        long processing = 0;
        long finished = 0;
        long failed = 0;
        long needsReview = 0;

        List<DetailedProfileResponse> items = new ArrayList<>(alumniList.size());
        for (Alumni a : alumniList) {
            switch (a.getStatus()) {
                case SCHEDULED -> scheduled++;
                case PENDING -> pending++;
                case PROCESSING -> processing++;
                case FINISHED -> finished++;
                case FAILED -> failed++;
            }
            if (Boolean.FALSE.equals(a.getFilterMatched())) {
                needsReview++;
            }
            items.add(new DetailedProfileResponse(
                    a.getUrl(),
                    a.getFullLinkedInUrl(),
                    a.getName(),
                    allowHttpsOnly(a.getProfilePic()),
                    a.getEducation(),
                    a.getYear(),
                    a.getFilterMatched(),
                    a.isFilterManualOverride(),
                    a.getStatus(),
                    a.getScheduled(),
                    a.getError(),
                    positionsBySlug.getOrDefault(a.getUrl(), List.of()),
                    notesBySlug.getOrDefault(a.getUrl(), List.of()),
                    a.getCreatedAt(),
                    a.getUpdatedAt()));
        }

        AdminProfileCounts counts = new AdminProfileCounts(
                alumniList.size(), scheduled, pending, processing, finished, failed, needsReview);
        return new AdminProfileListResponse(items, counts);
    }

    @Transactional
    public DetailedProfileResponse updateFilterOverride(String rawId, UpdateFilterRequest request) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));

        alumni.setFilterMatched(request.filterMatched());
        if (request.year() != null) {
            alumni.setYear(request.year());
        }
        boolean manual = request.manualOverride() != null
                ? request.manualOverride()
                : Boolean.TRUE.equals(request.filterMatched());
        alumni.setFilterManualOverride(manual);
        alumniRepository.save(alumni);
        return getProfile(slug);
    }

    @Transactional(readOnly = true)
    public DetailedProfileResponse getProfile(String rawId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));

        List<PositionItem> positions = positionRepository.findByAlumniUrlOrderByCreatedAtDesc(slug)
                .stream()
                .map(p -> new PositionItem(
                        p.getCompany().getName(),
                        allowHttpsOnly(p.getCompany().getLogo()),
                        p.getPosition(),
                        p.isLatest()))
                .toList();

        List<String> notes = noteRepository.findByAlumniUrlOrderByCreatedAtAsc(slug)
                .stream()
                .map(Note::getNote)
                .toList();

        return new DetailedProfileResponse(
                alumni.getUrl(),
                alumni.getFullLinkedInUrl(),
                alumni.getName(),
                allowHttpsOnly(alumni.getProfilePic()),
                alumni.getEducation(),
                alumni.getYear(),
                alumni.getFilterMatched(),
                alumni.isFilterManualOverride(),
                alumni.getStatus(),
                alumni.getScheduled(),
                alumni.getError(),
                positions,
                notes,
                alumni.getCreatedAt(),
                alumni.getUpdatedAt());
    }

    @Transactional
    public RetryResponse retrySingle(String rawId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));

        if (alumni.getStatus() != AlumniStatus.FAILED) {
            throw new ConflictException(
                    "PROFILE_NOT_FAILED",
                    "Only FAILED profiles can be retried; current status is " + alumni.getStatus());
        }
        alumni.setStatus(AlumniStatus.SCHEDULED);
        alumni.setScheduled(null);
        alumni.setError(null);
        alumni.setRetryCount(0);
        alumniRepository.save(alumni);
        ensurePendingOutbox(slug);
        return new RetryResponse(1);
    }

    @Transactional
    public RetryResponse retryBulk(BulkRetryRequest request) {
        if (request.retryAllFailed()) {
            List<String> failedSlugs = alumniRepository.findByStatus(AlumniStatus.FAILED)
                    .stream()
                    .map(Alumni::getUrl)
                    .toList();
            int count = alumniRepository.bulkRetryAllFailed();
            failedSlugs.forEach(this::ensurePendingOutbox);
            return new RetryResponse(count);
        }
        if (request.urls() == null || request.urls().isEmpty()) {
            throw new BadRequestException(
                    "EMPTY_RETRY_REQUEST",
                    "Provide urls list or set retryAllFailed=true");
        }
        if (request.urls().size() > maxBulkRetrySize) {
            throw new BadRequestException(
                    "RETRY_LIMIT_EXCEEDED",
                    "At most " + maxBulkRetrySize + " profiles can be retried at once");
        }
        List<String> slugs = request.urls().stream()
                .map(ProfileService::normalizeSlugOrUrl)
                .distinct()
                .toList();
        List<String> failedSlugs = alumniRepository.findAllByUrlIn(slugs)
                .stream()
                .filter(a -> a.getStatus() == AlumniStatus.FAILED)
                .map(Alumni::getUrl)
                .toList();
        int count = alumniRepository.bulkRetryFailedByUrls(slugs);
        failedSlugs.forEach(this::ensurePendingOutbox);
        return new RetryResponse(count);
    }

    private void ensurePendingOutbox(String slug) {
        if (!outboxEventRepository.existsByAggregateIdAndStatus(slug, OutboxStatus.PENDING)) {
            outboxEventRepository.save(new OutboxEvent("ALUMNI", slug, "RETRY", "{}"));
        }
    }

    @Transactional(readOnly = true)
    public void exportCsv(OutputStream outputStream) throws IOException {
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader(
                        "Name", "Profile Pic", "Latest Company", "Latest Position",
                        "Education", "Filter", "Year", "LinkedIn URL", "notes")
                .build();

        try (OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, format)) {

            int page = 0;
            Page<Alumni> slice;
            do {
                slice = alumniRepository.findByStatusOrderByCreatedAtDesc(
                        AlumniStatus.FINISHED, PageRequest.of(page, 100));
                List<Alumni> rows = slice.getContent();
                if (rows.isEmpty()) {
                    break;
                }
                List<String> slugs = rows.stream().map(Alumni::getUrl).toList();
                Map<String, List<Position>> positionsBySlug = positionRepository
                        .findByAlumniUrlInOrderByCreatedAtDesc(slugs)
                        .stream()
                        .collect(Collectors.groupingBy(p -> p.getAlumni().getUrl()));
                Map<String, List<String>> notesBySlug = new HashMap<>();
                for (Note note : noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(slugs)) {
                    notesBySlug.computeIfAbsent(note.getAlumni().getUrl(), k -> new ArrayList<>()).add(note.getNote());
                }

                for (Alumni a : rows) {
                    List<Position> orderedPositions = positionsBySlug.getOrDefault(a.getUrl(), List.of()).stream()
                            .sorted((p1, p2) -> Boolean.compare(p2.isLatest(), p1.isLatest()))
                            .toList();
                    String companies = orderedPositions.stream()
                            .map(p -> p.getCompany().getName())
                            .collect(Collectors.joining(", "));
                    String positions = orderedPositions.stream()
                            .map(Position::getPosition)
                            .collect(Collectors.joining(", "));
                    String joinedNotes = String.join(", ", notesBySlug.getOrDefault(a.getUrl(), List.of()));
                    String linkedInUrl = a.getFullLinkedInUrl();
                    if (!linkedInUrl.endsWith("/")) {
                        linkedInUrl = linkedInUrl + "/";
                    }

                    printer.printRecord(
                            CsvSanitizer.sanitizeCell(a.getName()),
                            CsvSanitizer.sanitizeCell(allowHttpsOnly(a.getProfilePic())),
                            CsvSanitizer.sanitizeCell(companies),
                            CsvSanitizer.sanitizeCell(positions),
                            CsvSanitizer.sanitizeCell(a.getEducation()),
                            formatFilter(a.getFilterMatched()),
                            a.getYear() != null ? a.getYear().toString() : "",
                            CsvSanitizer.sanitizeCell(linkedInUrl),
                            CsvSanitizer.sanitizeCell(joinedNotes));
                }
                printer.flush();
                page++;
            } while (slice.hasNext());
        }
    }

    private static String formatFilter(Boolean filterMatched) {
        if (filterMatched == null) {
            return "";
        }
        return Boolean.TRUE.equals(filterMatched) ? "Yes" : "No";
    }

    private static Position resolveLatestPosition(List<Position> positions) {
        if (positions.isEmpty()) {
            return null;
        }
        return positions.stream()
                .filter(Position::isLatest)
                .findFirst()
                .orElse(positions.get(0));
    }

    private static String normalizeSlugOrUrl(String input) {
        String trimmed = input.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return LinkedInUrlValidator.extractCanonicalSlug(trimmed);
        }
        return LinkedInUrlValidator.validateAndNormalizeSlug(trimmed);
    }

    private static String allowHttpsOnly(String url) {
        if (url != null && url.startsWith("https://")) {
            return url;
        }
        return null;
    }
}
