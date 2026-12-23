package com.alumx.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.AdminProfileListResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.BulkRetryRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.CreateNoteRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.DetailedProfileResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.NoteItem;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.PublicProfileStatsResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.UpdateFilterRequest;
import com.alumx.linkedindataextractor.api.dto.ProfileDtos.UpdateNoteRequest;
import com.alumx.linkedindataextractor.api.service.ProfileService;
import com.alumx.linkedindataextractor.core.domain.AlumniStatus;

@RestController
@RequestMapping("/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ResponseEntity<PublicProfilePageResponse> listPublicProfiles(
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "matched", required = false) Boolean matched,
            @RequestParam(value = "yearFrom", required = false) Integer yearFrom,
            @RequestParam(value = "yearTo", required = false) Integer yearTo) {
        return ResponseEntity.ok(profileService.listPublicProfiles(limit, page, matched, yearFrom, yearTo));
    }

    @GetMapping("/stats")
    public ResponseEntity<PublicProfileStatsResponse> getPublicProfileStats(
            @RequestParam(value = "matched", required = false) Boolean matched) {
        return ResponseEntity.ok(profileService.getPublicProfileStats(matched));
    }

    @GetMapping("/search")
    public ResponseEntity<PublicProfilePageResponse> searchPublicProfiles(
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "company", required = false) String company,
            @RequestParam(value = "position", required = false) String position,
            @RequestParam(value = "education", required = false) String education,
            @RequestParam(value = "year", required = false) Integer year,
            @RequestParam(value = "yearFrom", required = false) Integer yearFrom,
            @RequestParam(value = "yearTo", required = false) Integer yearTo,
            @RequestParam(value = "matched", required = false) Boolean matched,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "page", required = false) Integer page) {
        return ResponseEntity.ok(profileService.searchPublicProfiles(
                q, name, company, position, education, year, yearFrom, yearTo, matched, limit, page));
    }

    @GetMapping("/admin")
    public ResponseEntity<AdminProfileListResponse> listAdminProfiles(
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "page", required = false) Integer page,
            @RequestParam(value = "status", required = false) AlumniStatus status,
            @RequestParam(value = "matched", required = false) Boolean matched) {
        return ResponseEntity.ok(profileService.listAdminProfiles(limit, page, status, matched));
    }

    @GetMapping("/admin/search")
    public ResponseEntity<AdminProfileListResponse> searchAdminProfiles(
            @RequestParam(value = "q", required = false) String q,
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "company", required = false) String company,
            @RequestParam(value = "position", required = false) String position,
            @RequestParam(value = "education", required = false) String education,
            @RequestParam(value = "year", required = false) Integer year,
            @RequestParam(value = "status", required = false) AlumniStatus status,
            @RequestParam(value = "matched", required = false) Boolean matched,
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "page", required = false) Integer page) {
        return ResponseEntity.ok(profileService.searchAdminProfiles(
                q, name, company, position, education, year, status, matched, limit, page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DetailedProfileResponse> getProfile(@PathVariable("id") String id) {
        return ResponseEntity.ok(profileService.getProfile(id));
    }

    @PatchMapping("/{id}/filter")
    public ResponseEntity<DetailedProfileResponse> updateFilter(
            @PathVariable("id") String id,
            @Valid @RequestBody UpdateFilterRequest request) {
        return ResponseEntity.ok(profileService.updateFilterOverride(id, request));
    }

    @GetMapping("/export")
    public ResponseEntity<StreamingResponseBody> exportCsv() {
        StreamingResponseBody body = profileService::exportCsv;
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"alumni-export.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<RetryResponse> retrySingle(@PathVariable("id") String id) {
        return ResponseEntity.ok(profileService.retrySingle(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteProfile(@PathVariable("id") String id) {
        profileService.deleteProfile(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/retry")
    public ResponseEntity<RetryResponse> retryBulk(@Valid @RequestBody BulkRetryRequest request) {
        return ResponseEntity.ok(profileService.retryBulk(request));
    }

    @GetMapping("/{id}/notes")
    public ResponseEntity<List<NoteItem>> listNotes(@PathVariable("id") String id) {
        return ResponseEntity.ok(profileService.listNotes(id));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<NoteItem> addNote(
            @PathVariable("id") String id,
            @Valid @RequestBody CreateNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(profileService.addNote(id, request));
    }

    @PutMapping("/{id}/notes/{noteId}")
    public ResponseEntity<NoteItem> updateNote(
            @PathVariable("id") String id,
            @PathVariable("noteId") UUID noteId,
            @Valid @RequestBody UpdateNoteRequest request) {
        return ResponseEntity.ok(profileService.updateNote(id, noteId, request));
    }

    @DeleteMapping("/{id}/notes/{noteId}")
    public ResponseEntity<Void> deleteNote(
            @PathVariable("id") String id,
            @PathVariable("noteId") UUID noteId) {
        profileService.deleteNote(id, noteId);
        return ResponseEntity.noContent().build();
    }
}
