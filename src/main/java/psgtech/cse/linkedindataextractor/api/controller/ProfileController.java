package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.AdminProfileListResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.BulkRetryRequest;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.DetailedProfileResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PublicProfilePageResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.UpdateFilterRequest;
import psgtech.cse.linkedindataextractor.api.service.ProfileService;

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
            @RequestParam(value = "matched", required = false) Boolean matched) {
        return ResponseEntity.ok(profileService.listPublicProfiles(limit, page, matched));
    }

    @GetMapping("/admin")
    public ResponseEntity<AdminProfileListResponse> listAdminProfiles() {
        return ResponseEntity.ok(profileService.listAdminProfiles());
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
}
