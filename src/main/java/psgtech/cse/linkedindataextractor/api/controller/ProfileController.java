package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.BulkRetryRequest;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.DetailedProfileResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.PublicAlumniProfileResponse;
import psgtech.cse.linkedindataextractor.api.dto.ProfileDtos.RetryResponse;
import psgtech.cse.linkedindataextractor.api.service.ProfileService;

@RestController
@RequestMapping("/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ResponseEntity<List<PublicAlumniProfileResponse>> listPublicProfiles(
            @RequestParam(value = "limit", required = false) Integer limit,
            @RequestParam(value = "page", required = false) Integer page) {
        return ResponseEntity.ok(profileService.listPublicProfiles(limit, page));
    }

    @GetMapping("/{id}")
    public ResponseEntity<DetailedProfileResponse> getProfile(@PathVariable("id") String id) {
        return ResponseEntity.ok(profileService.getProfile(id));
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

    @PostMapping("/retry")
    public ResponseEntity<RetryResponse> retryBulk(@Valid @RequestBody BulkRetryRequest request) {
        return ResponseEntity.ok(profileService.retryBulk(request));
    }
}
