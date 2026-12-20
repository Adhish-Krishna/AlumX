package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.CreateInviteRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.InviteResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.WorkersOverviewResponse;
import psgtech.cse.linkedindataextractor.api.service.WorkerService;

/**
 * Admin endpoints for managing distributed browser workers and pairing invites.
 */
@RestController
@RequestMapping("/workers")
public class WorkerAdminController {

    private final WorkerService workerService;

    public WorkerAdminController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @GetMapping
    public WorkersOverviewResponse overview() {
        return workerService.getOverview();
    }

    @PostMapping("/invites")
    public ResponseEntity<InviteResponse> createInvite(@Valid @RequestBody CreateInviteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(workerService.createInvite(request));
    }

    @DeleteMapping("/invites/{inviteId}")
    public ResponseEntity<Void> deleteInvite(@PathVariable UUID inviteId) {
        workerService.deleteInvite(inviteId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{workerId}")
    public ResponseEntity<Void> revokeWorker(@PathVariable UUID workerId) {
        workerService.revokeWorker(workerId);
        return ResponseEntity.noContent().build();
    }
}
