package psgtech.cse.linkedindataextractor.api.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.ActiveInviteSummary;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.CreateInviteRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.InviteResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.LeaseJobResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.LeaseOutcome;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.RegisterWorkerRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.RegisterWorkerResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitEducationPayload;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitPositionPayload;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.SubmitResultRequest;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.WorkerSummaryResponse;
import psgtech.cse.linkedindataextractor.api.dto.WorkerDtos.WorkersOverviewResponse;
import psgtech.cse.linkedindataextractor.api.security.TokenHashUtil;
import psgtech.cse.linkedindataextractor.core.domain.Alumni;
import psgtech.cse.linkedindataextractor.core.domain.AlumniStatus;
import psgtech.cse.linkedindataextractor.core.domain.Company;
import psgtech.cse.linkedindataextractor.core.domain.Position;
import psgtech.cse.linkedindataextractor.core.domain.ProfileLease;
import psgtech.cse.linkedindataextractor.core.domain.Worker;
import psgtech.cse.linkedindataextractor.core.domain.WorkerDailyUsage;
import psgtech.cse.linkedindataextractor.core.domain.WorkerInvite;
import psgtech.cse.linkedindataextractor.core.domain.WorkerStatus;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;
import psgtech.cse.linkedindataextractor.core.exception.ResourceNotFoundException;
import psgtech.cse.linkedindataextractor.core.exception.UnauthorizedException;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterEvaluator;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterInput;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterInput.EducationInput;
import psgtech.cse.linkedindataextractor.core.filter.ProfileFilterInput.PositionInput;
import psgtech.cse.linkedindataextractor.core.repository.AlumniRepository;
import psgtech.cse.linkedindataextractor.core.repository.CompanyRepository;
import psgtech.cse.linkedindataextractor.core.repository.PositionRepository;
import psgtech.cse.linkedindataextractor.core.repository.ProfileLeaseRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerDailyUsageRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerInviteRepository;
import psgtech.cse.linkedindataextractor.core.repository.WorkerRepository;
import psgtech.cse.linkedindataextractor.core.settings.ProfileFilter;
import psgtech.cse.linkedindataextractor.core.settings.SettingsCacheService;

/**
 * Coordinates dynamic distributed browser workers: pairing invites, lease
 * assignment with FOR UPDATE SKIP LOCKED, same-IP cooldown, server-side
 * ProfileFilter evaluation, and expired-lease recovery. Never touches notes.
 */
@Service
public class WorkerService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final WorkerRepository workerRepository;
    private final WorkerInviteRepository inviteRepository;
    private final WorkerDailyUsageRepository dailyUsageRepository;
    private final ProfileLeaseRepository leaseRepository;
    private final AlumniRepository alumniRepository;
    private final CompanyRepository companyRepository;
    private final PositionRepository positionRepository;
    private final SettingsCacheService settingsCache;
    private final Clock clock;
    private final int onlineWindowSeconds;
    private final int defaultInviteHours;

    public WorkerService(
            WorkerRepository workerRepository,
            WorkerInviteRepository inviteRepository,
            WorkerDailyUsageRepository dailyUsageRepository,
            ProfileLeaseRepository leaseRepository,
            AlumniRepository alumniRepository,
            CompanyRepository companyRepository,
            PositionRepository positionRepository,
            SettingsCacheService settingsCache,
            Clock clock,
            @Value("${app.worker.online-window-seconds:120}") int onlineWindowSeconds,
            @Value("${app.worker.invite-expiration-hours:48}") int defaultInviteHours) {
        this.workerRepository = workerRepository;
        this.inviteRepository = inviteRepository;
        this.dailyUsageRepository = dailyUsageRepository;
        this.leaseRepository = leaseRepository;
        this.alumniRepository = alumniRepository;
        this.companyRepository = companyRepository;
        this.positionRepository = positionRepository;
        this.settingsCache = settingsCache;
        this.clock = clock;
        this.onlineWindowSeconds = onlineWindowSeconds;
        this.defaultInviteHours = defaultInviteHours;
    }

    @Transactional
    public InviteResponse createInvite(CreateInviteRequest request) {
        Instant now = clock.instant();
        int hours = request.expiresInHours() != null ? request.expiresInHours() : defaultInviteHours;
        String rawCode = TokenHashUtil.generateToken(18);
        WorkerInvite invite = new WorkerInvite(
                UUID.randomUUID(),
                request.label().trim(),
                TokenHashUtil.sha256Hex(rawCode),
                now.plusSeconds(hours * 3600L),
                now);
        inviteRepository.save(invite);
        return new InviteResponse(invite.getId(), invite.getLabel(), rawCode, invite.getExpiresAt(), invite.getCreatedAt());
    }

    @Transactional
    public void deleteInvite(UUID inviteId) {
        if (!inviteRepository.existsById(inviteId)) {
            throw new ResourceNotFoundException("INVITE_NOT_FOUND", "Invite not found");
        }
        inviteRepository.deleteById(inviteId);
    }

    @Transactional(readOnly = true)
    public WorkersOverviewResponse getOverview() {
        Instant now = clock.instant();
        Instant onlineCutoff = now.minusSeconds(onlineWindowSeconds);
        LocalDate todayIst = todayIst();
        int dailyLimit = settingsCache.getWorkerDailyLimit();
        List<Worker> workers = workerRepository.findAllByOrderByCreatedAtDesc();
        List<UUID> ids = workers.stream().map(Worker::getId).toList();
        Map<UUID, String> activeSlugByWorker = new HashMap<>();
        Map<UUID, Integer> todayCountByWorker = new HashMap<>();
        if (!ids.isEmpty()) {
            for (ProfileLease lease : leaseRepository.findByWorkerIdIn(ids)) {
                activeSlugByWorker.put(lease.getWorker().getId(), lease.getUrl());
            }
            for (WorkerDailyUsage usage : dailyUsageRepository.findByIdWorkerIdInAndIdUsageDate(ids, todayIst)) {
                todayCountByWorker.put(usage.getId().getWorkerId(), usage.getLeasedCount());
            }
        }
        List<WorkerSummaryResponse> workerRows = workers.stream()
                .map(w -> new WorkerSummaryResponse(
                        w.getId(),
                        w.getName(),
                        w.getStatus(),
                        w.getStatus() == WorkerStatus.ACTIVE
                                && w.getLastSeenAt() != null
                                && w.getLastSeenAt().isAfter(onlineCutoff),
                        w.getLastIp(),
                        w.getLastSeenAt(),
                        activeSlugByWorker.get(w.getId()),
                        todayCountByWorker.getOrDefault(w.getId(), 0),
                        dailyLimit,
                        w.getCreatedAt()))
                .toList();

        List<ActiveInviteSummary> invites = inviteRepository
                .findByUsedAtIsNullAndExpiresAtAfterOrderByCreatedAtDesc(now)
                .stream()
                .map(i -> new ActiveInviteSummary(i.getId(), i.getLabel(), i.getExpiresAt(), i.getCreatedAt()))
                .toList();

        return new WorkersOverviewResponse(workerRows, invites);
    }

    @Transactional
    public void revokeWorker(UUID workerId) {
        Worker worker = workerRepository.findById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("WORKER_NOT_FOUND", "Worker not found"));
        worker.setStatus(WorkerStatus.REVOKED);
        for (ProfileLease lease : leaseRepository.findByWorkerIdIn(List.of(workerId))) {
            releaseLease(lease);
        }
    }

    @Transactional
    public void disconnectWorker(String bearerToken) {
        Worker worker = authenticateWorker(bearerToken);
        worker.setStatus(WorkerStatus.DISCONNECTED);
        for (ProfileLease lease : leaseRepository.findByWorkerIdIn(List.of(worker.getId()))) {
            releaseLease(lease);
        }
    }

    @Transactional
    public RegisterWorkerResponse register(RegisterWorkerRequest request, String clientIp) {
        Instant now = clock.instant();
        String codeHash = TokenHashUtil.sha256Hex(request.inviteCode().trim());
        WorkerInvite invite = inviteRepository.findByCodeHash(codeHash)
                .orElseThrow(() -> new UnauthorizedException("INVALID_INVITE", "Invalid or expired invite code"));
        if (invite.getUsedAt() != null || !invite.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException("INVALID_INVITE", "Invalid or expired invite code");
        }
        invite.setUsedAt(now);

        String rawToken = TokenHashUtil.generateToken(32);
        String name = invite.getLabel();
        Worker worker = new Worker(UUID.randomUUID(), name, TokenHashUtil.sha256Hex(rawToken), now);
        worker.setLastIp(sanitizeIp(clientIp));
        worker.setLastSeenAt(now);
        workerRepository.save(worker);

        return new RegisterWorkerResponse(worker.getId(), worker.getName(), rawToken);
    }

    @Transactional
    public LeaseOutcome leaseNext(String bearerToken, String clientIp) {
        Worker worker = authenticateWorker(bearerToken);
        Instant now = clock.instant();
        String ip = sanitizeIp(clientIp);
        worker.setLastSeenAt(now);
        worker.setLastIp(ip);

        if (worker.getStatus() == WorkerStatus.BLOCKED || worker.getStatus() == WorkerStatus.PAUSED) {
            worker.setStatus(WorkerStatus.ACTIVE);
        }

        // Enforce per-worker calendar-day limit aligned to 12:00 AM IST (Asia/Kolkata).
        LocalDate todayIst = todayIst();
        int dailyLimit = settingsCache.getWorkerDailyLimit();
        WorkerDailyUsage.Key usageKey = new WorkerDailyUsage.Key(worker.getId(), todayIst);
        WorkerDailyUsage usage = dailyUsageRepository.findById(usageKey)
                .orElseGet(() -> new WorkerDailyUsage(worker.getId(), todayIst, 0));
        if (usage.getLeasedCount() >= dailyLimit) {
            return new LeaseOutcome(null, true);
        }

        // Hostel / campus Wi-Fi safety: avoid two workers on the same public IP hitting LinkedIn back-to-back.
        int sameIpCooldownSec = settingsCache.getWorkerSameIpCooldownSeconds();
        if (sameIpCooldownSec > 0 && ip != null) {
            Instant cutoff = now.minusSeconds(sameIpCooldownSec);
            if (workerRepository.existsByLastIpAndLastSeenAtAfterAndIdNot(ip, cutoff, worker.getId())) {
                return new LeaseOutcome(null, false);
            }
        }

        Optional<Alumni> candidateOpt = alumniRepository.findNextDueForLease(now);
        if (candidateOpt.isEmpty()) {
            return new LeaseOutcome(null, false);
        }
        Alumni alumni = candidateOpt.get();
        int leaseTimeoutSec = settingsCache.getWorkerLeaseTimeoutSeconds();
        Instant expiresAt = now.plusSeconds(leaseTimeoutSec);

        usage.setLeasedCount(usage.getLeasedCount() + 1);
        dailyUsageRepository.save(usage);

        alumni.setStatus(AlumniStatus.PROCESSING);
        alumni.setError(null);
        leaseRepository.deleteByUrl(alumni.getUrl());
        leaseRepository.save(new ProfileLease(alumni.getUrl(), worker, now, expiresAt));

        return new LeaseOutcome(
                new LeaseJobResponse(alumni.getUrl(), alumni.getFullLinkedInUrl(), expiresAt),
                false);
    }

    private LocalDate todayIst() {
        return LocalDate.now(clock.withZone(IST));
    }

    @Transactional
    public void submitResult(String bearerToken, SubmitResultRequest request, String clientIp) {
        Worker worker = authenticateWorker(bearerToken);
        Instant now = clock.instant();
        worker.setLastSeenAt(now);
        worker.setLastIp(sanitizeIp(clientIp));

        Alumni alumni = alumniRepository.findById(request.slug())
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Unknown profile slug"));

        ProfileLease lease = leaseRepository.findByUrlAndWorkerId(request.slug(), worker.getId())
                .orElseThrow(() -> new UnauthorizedException("LEASE_INVALID", "Worker does not hold an active lease for this profile"));

        String status = request.status();
        if ("RATE_LIMITED".equals(status) || "BLOCKED".equals(status) || "SESSION_REJECTED".equals(status)) {
            worker.setStatus(WorkerStatus.BLOCKED);
            releaseLease(lease);
            return;
        }

        leaseRepository.delete(lease);

        if ("FAILED".equals(status) || "NOT_FOUND".equals(status)) {
            int maxRetries = settingsCache.getMaxProfileRetries();
            int nextRetry = alumni.getRetryCount() + 1;
            alumni.setError(safeError(request.error() != null ? request.error() : status));
            if ("NOT_FOUND".equals(status) || nextRetry > maxRetries) {
                alumni.setStatus(AlumniStatus.FAILED);
            } else {
                alumni.setRetryCount(nextRetry);
                alumni.setStatus(AlumniStatus.SCHEDULED);
                alumni.setScheduled(now.plusSeconds(60));
            }
            return;
        }

        // FINISHED: validate HTTPS URLs, evaluate global ProfileFilter server-side, save normalized tables (never notes).
        String profilePic = validateHttpsUrl(request.profilePic(), "profilePic");
        alumni.setName(request.fullName());
        alumni.setProfilePic(profilePic);
        alumni.setEducation(request.educationSummary());
        alumni.setError(null);

        List<PositionInput> posInputs = request.positions() == null ? List.of() : request.positions().stream()
                .map(p -> new PositionInput(p.company(), p.title()))
                .toList();
        List<EducationInput> eduInputs = request.educations() == null ? List.of() : request.educations().stream()
                .map(e -> new EducationInput(e.school(), e.degree(), e.fieldOfStudy(), e.startYear(), e.endYear()))
                .toList();

        ProfileFilter filter = settingsCache.getProfileFilter().orElse(null);
        ProfileFilterEvaluator.EvaluationResult eval = ProfileFilterEvaluator.evaluateWithYear(
                filter,
                new ProfileFilterInput(
                        request.fullName(),
                        request.educationSummary(),
                        request.graduationYear(),
                        posInputs,
                        eduInputs));

        if (!alumni.isFilterManualOverride()) {
            alumni.setFilterMatched(eval.matched());
            alumni.setYear(eval.year());
        } else if (alumni.getYear() == null) {
            alumni.setYear(eval.year());
        }

        positionRepository.deleteByAlumniUrl(alumni.getUrl());
        if (request.positions() != null) {
            for (SubmitPositionPayload item : request.positions()) {
                String logo = validateHttpsUrl(item.logo(), "company logo");
                Company company = companyRepository.save(new Company(item.company().trim(), logo));
                positionRepository.save(new Position(alumni, company, item.title().trim(), item.latest()));
            }
        }
        alumni.setStatus(AlumniStatus.FINISHED);
    }

    @Transactional
    public int releaseExpiredLeases() {
        Instant now = clock.instant();
        List<ProfileLease> expired = leaseRepository.findByExpiresAtBefore(now);
        for (ProfileLease lease : expired) {
            releaseLease(lease);
        }
        return expired.size();
    }

    private void releaseLease(ProfileLease lease) {
        alumniRepository.findById(lease.getUrl()).ifPresent(alumni -> {
            if (alumni.getStatus() == AlumniStatus.PROCESSING) {
                alumni.setStatus(AlumniStatus.SCHEDULED);
            }
        });
        leaseRepository.delete(lease);
    }

    private Worker authenticateWorker(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("MISSING_WORKER_TOKEN", "Missing worker bearer token");
        }
        String rawToken = authHeader.substring("Bearer ".length()).trim();
        if (rawToken.isEmpty() || rawToken.length() > 256) {
            throw new UnauthorizedException("INVALID_WORKER_TOKEN", "Invalid worker token");
        }
        Worker worker = workerRepository.findByTokenHash(TokenHashUtil.sha256Hex(rawToken))
                .orElseThrow(() -> new UnauthorizedException("INVALID_WORKER_TOKEN", "Invalid worker token"));
        if (worker.getStatus() == WorkerStatus.REVOKED) {
            throw new UnauthorizedException("WORKER_REVOKED", "This worker token has been revoked");
        }
        if (worker.getStatus() == WorkerStatus.DISCONNECTED) {
            throw new UnauthorizedException("WORKER_DISCONNECTED", "This worker has disconnected");
        }
        return worker;
    }

    private static String validateHttpsUrl(String url, String fieldName) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String trimmed = url.trim();
        if (!trimmed.startsWith("https://")) {
            throw new BadRequestException("INVALID_URL", "Field '" + fieldName + "' must use https://");
        }
        return trimmed;
    }

    private static String sanitizeIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        String trimmed = ip.trim();
        return trimmed.length() <= 64 ? trimmed : trimmed.substring(0, 64);
    }

    private static String safeError(String value) {
        if (value == null || value.isBlank()) {
            return "SCRAPE_FAILED";
        }
        String cleaned = value.replaceAll("[^A-Za-z0-9 _.-]", "");
        return cleaned.substring(0, Math.min(200, cleaned.length()));
    }
}
