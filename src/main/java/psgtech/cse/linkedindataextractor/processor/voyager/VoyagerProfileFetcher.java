package psgtech.cse.linkedindataextractor.processor.voyager;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInApiException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInBlockedException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInRateLimitedException;
import psgtech.cse.linkedindataextractor.processor.exception.ProfileNotFoundException;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;
import psgtech.cse.linkedindataextractor.processor.exception.UpstreamUnavailableException;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;
import psgtech.cse.linkedindataextractor.processor.model.LinkedInSession;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationEntry;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.EducationSummary;
import psgtech.cse.linkedindataextractor.processor.voyager.VoyagerExtractor.TopCard;

/**
 * Multi-strategy LinkedIn profile fetcher: identity first, then dash sections
 * with bounded concurrency (Semaphore(3)) and profileView REST fallback.
 */
@Component
public class VoyagerProfileFetcher {

    private static final String PROFILE_DECORATION =
            "com.linkedin.voyager.dash.deco.identity.profile.FullProfile-77";
    private static final String PAGE_SIZE = "100";
    private static final int SECTION_CONCURRENCY = 3;

    private final VoyagerHttpClient client;

    public VoyagerProfileFetcher(VoyagerHttpClient client) {
        this.client = client;
    }

    public ExtractedProfile fetch(String publicIdentifier, LinkedInSession session) {
        TopCard topCard = null;
        Map<String, Object> cachedProfileView = null;

        try {
            Map<String, Object> identityPayload = client.getVoyager(
                    "identity/dash/profiles",
                    Map.of(
                            "q", "memberIdentity",
                            "memberIdentity", publicIdentifier,
                            "decorationId", PROFILE_DECORATION),
                    session);
            Map<String, Object> entity = VoyagerExtractor.findProfileEntity(identityPayload);
            if (entity == null) {
                throw new UpstreamUnavailableException("Dash returned no profile entity");
            }
            topCard = VoyagerExtractor.extractTopCard(entity, publicIdentifier);
        } catch (LinkedInBlockedException | LinkedInRateLimitedException
                 | SessionRejectedException | ProfileNotFoundException ex) {
            throw ex;
        } catch (LinkedInApiException dashFailure) {
            cachedProfileView = fetchProfileView(publicIdentifier, session);
            topCard = VoyagerExtractor.extractTopCardFromProfileView(cachedProfileView, publicIdentifier);
        }

        List<ExtractedPosition> positions = List.of();
        List<EducationEntry> educations = List.of();
        boolean positionsFetched = false;
        boolean educationsFetched = false;

        if (topCard.profileUrn() != null) {
            DashSections dashSections = fetchDashSections(topCard.profileUrn(), session);
            if (dashSections.positions() != null) {
                positions = dashSections.positions();
                positionsFetched = true;
            }
            if (dashSections.educations() != null) {
                educations = dashSections.educations();
                educationsFetched = true;
            }
        }

        if (!positionsFetched || !educationsFetched) {
            if (cachedProfileView == null) {
                try {
                    cachedProfileView = fetchProfileView(publicIdentifier, session);
                } catch (LinkedInBlockedException | LinkedInRateLimitedException
                         | SessionRejectedException | ProfileNotFoundException ex) {
                    throw ex;
                } catch (LinkedInApiException ignored) {
                    // Keep whatever dash already resolved.
                }
            }
            if (cachedProfileView != null) {
                Map<String, Object> resolvedView = VoyagerNormalizer.resolve(cachedProfileView);
                Map<String, Object> viewPayload = resolvedView.isEmpty() ? cachedProfileView : resolvedView;
                if (!positionsFetched) {
                    positions = VoyagerExtractor.extractProfileViewPositions(viewPayload);
                }
                if (!educationsFetched) {
                    educations = VoyagerExtractor.extractProfileViewEducations(viewPayload);
                }
            }
        }

        EducationSummary eduSummary = VoyagerExtractor.summarizeEducation(educations);
        return new ExtractedProfile(
                topCard.publicIdentifier(),
                topCard.profileUrn(),
                topCard.fullName(),
                topCard.profilePic(),
                eduSummary.summary(),
                eduSummary.graduationYear(),
                null,
                positions,
                educations);
    }

    private Map<String, Object> fetchProfileView(String publicIdentifier, LinkedInSession session) {
        return client.getVoyager("identity/profiles/" + publicIdentifier + "/profileView", Map.of(), session);
    }

    private DashSections fetchDashSections(String profileUrn, LinkedInSession session) {
        Semaphore semaphore = new Semaphore(SECTION_CONCURRENCY);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            CompletableFuture<List<ExtractedPosition>> posFuture = CompletableFuture.supplyAsync(() -> {
                acquire(semaphore);
                try {
                    Map<String, Object> groups = fetchDashCollection(
                            "identity/dash/profilePositionGroups", profileUrn, session);
                    Map<String, Object> roles = fetchDashCollection(
                            "identity/dash/profilePositions", profileUrn, session);
                    return VoyagerExtractor.extractDashPositions(groups, roles);
                } catch (LinkedInBlockedException | LinkedInRateLimitedException | SessionRejectedException ex) {
                    throw ex;
                } catch (LinkedInApiException ex) {
                    return null;
                } finally {
                    semaphore.release();
                }
            }, executor);

            CompletableFuture<List<EducationEntry>> eduFuture = CompletableFuture.supplyAsync(() -> {
                acquire(semaphore);
                try {
                    Map<String, Object> educations = fetchDashCollection(
                            "identity/dash/profileEducations", profileUrn, session);
                    return VoyagerExtractor.extractDashEducations(educations);
                } catch (LinkedInBlockedException | LinkedInRateLimitedException | SessionRejectedException ex) {
                    throw ex;
                } catch (LinkedInApiException ex) {
                    return null;
                } finally {
                    semaphore.release();
                }
            }, executor);

            return new DashSections(joinOrRethrow(posFuture), joinOrRethrow(eduFuture));
        }
    }

    private Map<String, Object> fetchDashCollection(String path, String profileUrn, LinkedInSession session) {
        Map<String, Object> payload = client.getVoyager(
                path,
                Map.of("q", "viewee", "profileUrn", profileUrn, "count", PAGE_SIZE),
                session);
        Map<String, Object> resolved = VoyagerNormalizer.resolve(payload);
        return resolved.isEmpty() ? payload : resolved;
    }

    private static void acquire(Semaphore semaphore) {
        try {
            semaphore.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new UpstreamUnavailableException("Interrupted while waiting for section slot", ex);
        }
    }

    private static <T> T joinOrRethrow(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException ex) {
            if (ex.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new UpstreamUnavailableException("Section fetch failed", ex.getCause());
        }
    }

    private record DashSections(List<ExtractedPosition> positions, List<EducationEntry> educations) {
    }
}
