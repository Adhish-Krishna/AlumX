package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.LeaseJobResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.LeaseOutcome;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.RegisterWorkerRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.RegisterWorkerResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitResultRequest;
import psgtech.cse.linkedindataextractor.api.service.WorkerService;

/**
 * Pull-based endpoints used by distributed student browser extensions.
 * Authenticated via one-time invite code (/register) or Bearer worker token.
 */
@RestController
@RequestMapping("/worker")
public class WorkerController {

    private final WorkerService workerService;

    public WorkerController(WorkerService workerService) {
        this.workerService = workerService;
    }

    @PostMapping("/register")
    public RegisterWorkerResponse register(
            @Valid @RequestBody RegisterWorkerRequest request,
            HttpServletRequest servletRequest) {
        return workerService.register(request, servletRequest.getRemoteAddr());
    }

    @PostMapping("/lease")
    public ResponseEntity<LeaseJobResponse> lease(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            HttpServletRequest servletRequest) {
        LeaseOutcome outcome = workerService.leaseNext(authHeader, servletRequest.getRemoteAddr());
        if (outcome.dailyLimitReached()) {
            return ResponseEntity.noContent()
                    .header("X-Alumx-Limit-Reached", "true")
                    .build();
        }
        if (outcome.job() == null) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(outcome.job());
    }

    @PostMapping("/submit")
    public ResponseEntity<Void> submit(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody SubmitResultRequest request,
            HttpServletRequest servletRequest) {
        workerService.submitResult(authHeader, request, servletRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/disconnect")
    public ResponseEntity<Void> disconnect(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        workerService.disconnectWorker(authHeader);
        return ResponseEntity.noContent().build();
    }
}
