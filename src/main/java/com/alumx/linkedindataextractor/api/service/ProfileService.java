package com.alumx.linkedindataextractor.api.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.AdminProfileCounts;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.AdminProfileListResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.BulkRetryRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.CreateNoteRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.DetailedProfileResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.NoteItem;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PositionItem;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicAlumniProfileResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicAlumniYearGroup;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfileStatsResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.UpdateFilterRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.UpdateNoteRequest;
import com.alumx.linkedindataextractor.api.validation.CsvSanitizer;
import com.alumx.linkedindataextractor.api.validation.LinkedInUrlValidator;
import com.alumx.linkedindataextractor.core.domain.Alumni;
import com.alumx.linkedindataextractor.core.domain.AlumniStatus;
import com.alumx.linkedindataextractor.core.domain.Note;
import com.alumx.linkedindataextractor.core.domain.Position;
import com.alumx.linkedindataextractor.core.exception.BadRequestException;
import com.alumx.linkedindataextractor.core.exception.ConflictException;
import com.alumx.linkedindataextractor.core.exception.ResourceNotFoundException;
import com.alumx.linkedindataextractor.core.repository.AdminStatusCountsProjection;
import com.alumx.linkedindataextractor.core.repository.AlumniRepository;
import com.alumx.linkedindataextractor.core.repository.AlumniSearchCriteria;
import com.alumx.linkedindataextractor.core.repository.NoteRepository;
import com.alumx.linkedindataextractor.core.repository.PositionRepository;
import com.alumx.linkedindataextractor.core.repository.PublicProfileStatsProjection;

@Service
public class ProfileService {

    private static final int MAX_SEARCH_TERM_LENGTH = 100;
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    private final AlumniRepository alumniRepository;
    private final PositionRepository positionRepository;
    private final NoteRepository noteRepository;
    private final int maxPageLimit;
    private final int defaultPageLimit;
    private final int maxBulkRetrySize;

    public ProfileService(
            AlumniRepository alumniRepository,
            PositionRepository positionRepository,
            NoteRepository noteRepository,
            @Value("${app.profile.max-page-limit:100}") int maxPageLimit,
            @Value("${app.profile.default-page-limit:25}") int defaultPageLimit,
            @Value("${app.profile.max-bulk-retry-size:500}") int maxBulkRetrySize) {
        this.alumniRepository = alumniRepository;
        this.positionRepository = positionRepository;
        this.noteRepository = noteRepository;
        this.maxPageLimit = maxPageLimit;
        this.defaultPageLimit = defaultPageLimit;
        this.maxBulkRetrySize = maxBulkRetrySize;
    }

    @Transactional(readOnly = true)
    public PublicProfilePageResponse listPublicProfiles(
            Integer limit, Integer page, Boolean matched, Integer yearFrom, Integer yearTo) {
        PageRequest pageable = validatePagination(limit, page);
        Integer validYearFrom = validateYear(yearFrom);
        Integer validYearTo = validateYear(yearTo);
        validateYearRange(validYearFrom, validYearTo);

        Page<Alumni> alumniPage;
        if (validYearFrom != null || validYearTo != null) {
            AlumniSearchCriteria criteria = new AlumniSearchCriteria(
                    null, null, null, null, null, null, validYearFrom, validYearTo,
                    AlumniStatus.FINISHED, matched, false, true);
            alumniPage = alumniRepository.searchAlumni(criteria, pageable);
        } else {
            alumniPage = matched == null
                    ? alumniRepository.findPublicOrdered(AlumniStatus.FINISHED, pageable)
                    : alumniRepository.findPublicOrderedByMatched(AlumniStatus.FINISHED, matched, pageable);
        }
        return buildPublicGroupedResponse(alumniPage, pageable.getPageNumber(), pageable.getPageSize());
    }

    @Transactional(readOnly = true)
    public PublicProfileStatsResponse getPublicProfileStats(Boolean matched) {
        PublicProfileStatsProjection stats = alumniRepository.getPublicProfileStats(matched);
        return new PublicProfileStatsResponse(
                stats.total(),
                stats.companyCount(),
                stats.minYear(),
                stats.maxYear(),
                stats.decades());
    }

    @Transactional(readOnly = true)
    public PublicProfilePageResponse searchPublicProfiles(
            String q,
            String name,
            String company,
            String position,
            String education,
            Integer year,
            Integer yearFrom,
            Integer yearTo,
            Boolean matched,
            Integer limit,
            Integer page) {
        PageRequest pageable = validatePagination(limit, page);
        Integer validYearFrom = validateYear(yearFrom);
        Integer validYearTo = validateYear(yearTo);
        validateYearRange(validYearFrom, validYearTo);
        AlumniSearchCriteria criteria = new AlumniSearchCriteria(
                validateSearchTerm("q", q),
                validateSearchTerm("name", name),
                validateSearchTerm("company", company),
                validateSearchTerm("position", position),
                validateSearchTerm("education", education),
                validateYear(year),
                validYearFrom,
                validYearTo,
                AlumniStatus.FINISHED,
                matched,
                false,
                true);
        Page<Alumni> alumniPage = alumniRepository.searchAlumni(criteria, pageable);
        return buildPublicGroupedResponse(alumniPage, pageable.getPageNumber(), pageable.getPageSize());
    }

    private PublicProfilePageResponse buildPublicGroupedResponse(Page<Alumni> alumniPage, int page, int limit) {
        List<Alumni> alumniList = alumniPage.getContent();
        if (alumniList.isEmpty()) {
            return new PublicProfilePageResponse(
                    List.of(), page, limit, alumniPage.getTotalElements(), alumniPage.hasNext());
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

        // Preserves SQL order: year ASC NULLS LAST, created_at DESC, url ASC (LinkedHashMap supports null keys)
        Map<Integer, List<PublicAlumniProfileResponse>> groupedByYear = new LinkedHashMap<>();
        for (Alumni a : alumniList) {
            Position latestPos = resolveLatestPosition(positionsBySlug.getOrDefault(a.getUrl(), List.of()));
            String latestCompany = latestPos != null ? latestPos.getCompany().getName() : null;
            String latestTitle = latestPos != null ? latestPos.getPosition() : null;
            PublicAlumniProfileResponse item = new PublicAlumniProfileResponse(
                    a.getName(),
                    allowHttpsOnly(a.getProfilePic()),
                    latestCompany,
                    latestTitle,
                    a.getEducation(),
                    a.getFilterMatched(),
                    a.getYear(),
                    a.getFullLinkedInUrl(),
                    notesBySlug.getOrDefault(a.getUrl(), List.of()));
            groupedByYear.computeIfAbsent(a.getYear(), k -> new ArrayList<>()).add(item);
        }

        List<PublicAlumniYearGroup> groups = groupedByYear.entrySet().stream()
                .map(entry -> new PublicAlumniYearGroup(entry.getKey(), entry.getValue()))
                .toList();

        return new PublicProfilePageResponse(
                groups, page, limit, alumniPage.getTotalElements(), alumniPage.hasNext());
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

        alumniRepository.delete(alumni);
    }

    @Transactional(readOnly = true)
    public AdminProfileListResponse listAdminProfiles(
            Integer limit, Integer page, AlumniStatus status, Boolean matched) {
        PageRequest pageable = validatePagination(limit, page);
        Page<Alumni> alumniPage;
        if (status != null && matched != null) {
            alumniPage = alumniRepository.findAdminOrderedByStatusAndMatched(status, matched, pageable);
        } else if (status != null) {
            alumniPage = alumniRepository.findAdminOrderedByStatus(status, pageable);
        } else if (matched != null) {
            alumniPage = alumniRepository.findAdminOrderedByMatched(matched, pageable);
        } else {
            alumniPage = alumniRepository.findAdminOrdered(pageable);
        }
        return buildAdminPageResponse(alumniPage, pageable.getPageNumber(), pageable.getPageSize());
    }

    @Transactional(readOnly = true)
    public AdminProfileListResponse searchAdminProfiles(
            String q,
            String name,
            String company,
            String position,
            String education,
            Integer year,
            AlumniStatus status,
            Boolean matched,
            Integer limit,
            Integer page) {
        PageRequest pageable = validatePagination(limit, page);
        AlumniSearchCriteria criteria = new AlumniSearchCriteria(
                validateSearchTerm("q", q),
                validateSearchTerm("name", name),
                validateSearchTerm("company", company),
                validateSearchTerm("position", position),
                validateSearchTerm("education", education),
                validateYear(year),
                null,
                null,
                status,
                matched,
                true,
                false);
        Page<Alumni> alumniPage = alumniRepository.searchAlumni(criteria, pageable);
        return buildAdminPageResponse(alumniPage, pageable.getPageNumber(), pageable.getPageSize());
    }

    private AdminProfileListResponse buildAdminPageResponse(Page<Alumni> alumniPage, int page, int limit) {
        AdminStatusCountsProjection countsProjection = alumniRepository.countAdminStatuses();
        AdminProfileCounts counts = new AdminProfileCounts(
                countsProjection.all(),
                countsProjection.scheduled(),
                countsProjection.pending(),
                countsProjection.processing(),
                countsProjection.finished(),
                countsProjection.failed(),
                countsProjection.needsReview());

        List<Alumni> alumniList = alumniPage.getContent();
        if (alumniList.isEmpty()) {
            return new AdminProfileListResponse(
                    List.of(), counts, page, limit, alumniPage.getTotalElements(), alumniPage.hasNext());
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
        Map<String, List<NoteItem>> noteItemsBySlug = new HashMap<>();
        for (Note note : noteRepository.findByAlumniUrlInOrderByCreatedAtAsc(slugs)) {
            String url = note.getAlumni().getUrl();
            notesBySlug.computeIfAbsent(url, k -> new ArrayList<>()).add(note.getNote());
            noteItemsBySlug.computeIfAbsent(url, k -> new ArrayList<>())
                    .add(new NoteItem(note.getId(), note.getNote(), note.getCreatedAt()));
        }

        List<DetailedProfileResponse> items = new ArrayList<>(alumniList.size());
        for (Alumni a : alumniList) {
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
                    noteItemsBySlug.getOrDefault(a.getUrl(), List.of()),
                    a.getCreatedAt(),
                    a.getUpdatedAt()));
        }

        return new AdminProfileListResponse(
                items, counts, page, limit, alumniPage.getTotalElements(), alumniPage.hasNext());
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

        List<Note> noteEntities = noteRepository.findByAlumniUrlOrderByCreatedAtAsc(slug);
        List<String> notes = noteEntities.stream()
                .map(Note::getNote)
                .toList();
        List<NoteItem> noteItems = noteEntities.stream()
                .map(n -> new NoteItem(n.getId(), n.getNote(), n.getCreatedAt()))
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
                noteItems,
                alumni.getCreatedAt(),
                alumni.getUpdatedAt());
    }

    @Transactional(readOnly = true)
    public List<NoteItem> listNotes(String rawId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        if (!alumniRepository.existsById(slug)) {
            throw new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found");
        }
        return noteRepository.findByAlumniUrlOrderByCreatedAtAsc(slug)
                .stream()
                .map(n -> new NoteItem(n.getId(), n.getNote(), n.getCreatedAt()))
                .toList();
    }

    @Transactional
    public NoteItem addNote(String rawId, CreateNoteRequest request) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));
        Note saved = noteRepository.save(new Note(alumni, request.note().trim()));
        return new NoteItem(saved.getId(), saved.getNote(), saved.getCreatedAt());
    }

    @Transactional
    public NoteItem updateNote(String rawId, UUID noteId, UpdateNoteRequest request) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Note note = noteRepository.findById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("NOTE_NOT_FOUND", "Note not found"));
        if (!note.getAlumni().getUrl().equals(slug)) {
            throw new ResourceNotFoundException("NOTE_NOT_FOUND", "Note not found for this profile");
        }
        note.setNote(request.note().trim());
        Note saved = noteRepository.save(note);
        return new NoteItem(saved.getId(), saved.getNote(), saved.getCreatedAt());
    }

    @Transactional
    public void deleteNote(String rawId, UUID noteId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Note note = noteRepository.findById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("NOTE_NOT_FOUND", "Note not found"));
        if (!note.getAlumni().getUrl().equals(slug)) {
            throw new ResourceNotFoundException("NOTE_NOT_FOUND", "Note not found for this profile");
        }
        noteRepository.delete(note);
    }

    @Transactional
    public RetryResponse retrySingle(String rawId) {
        String slug = LinkedInUrlValidator.validateAndNormalizeSlug(rawId);
        Alumni alumni = alumniRepository.findById(slug)
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));

        if (alumni.getStatus() != AlumniStatus.FAILED && alumni.getStatus() != AlumniStatus.FINISHED) {
            throw new ConflictException(
                    "PROFILE_NOT_RETRYABLE",
                    "Only FAILED or FINISHED profiles can be retried; current status is " + alumni.getStatus());
        }
        alumni.setStatus(AlumniStatus.SCHEDULED);
        alumni.setScheduled(null);
        alumni.setError(null);
        alumni.setRetryCount(0);
        alumniRepository.save(alumni);
        return new RetryResponse(1);
    }

    @Transactional
    public RetryResponse retryBulk(BulkRetryRequest request) {
        if (request.retryAllFailed()) {
            int count = alumniRepository.bulkRetryAllFailed();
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
        int count = alumniRepository.bulkRetryFailedByUrls(slugs);
        return new RetryResponse(count);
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

    private PageRequest validatePagination(Integer limit, Integer page) {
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
        if ((long) resolvedPage * resolvedLimit > Integer.MAX_VALUE) {
            throw new BadRequestException("INVALID_PAGINATION", "page offset is too large");
        }
        return PageRequest.of(resolvedPage, resolvedLimit);
    }

    private static String validateSearchTerm(String paramName, String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_SEARCH_TERM_LENGTH) {
            throw new BadRequestException(
                    "INVALID_SEARCH",
                    paramName + " must be at most " + MAX_SEARCH_TERM_LENGTH + " characters");
        }
        return trimmed;
    }

    private static Integer validateYear(Integer year) {
        if (year == null) {
            return null;
        }
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new BadRequestException(
                    "INVALID_SEARCH",
                    "year must be between " + MIN_YEAR + " and " + MAX_YEAR);
        }
        return year;
    }

    private static void validateYearRange(Integer yearFrom, Integer yearTo) {
        if (yearFrom != null && yearTo != null && yearFrom > yearTo) {
            throw new BadRequestException(
                    "INVALID_SEARCH",
                    "yearFrom must be <= yearTo");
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
