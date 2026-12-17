package psgtech.cse.linkedindataextractor.processor.voyager;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import psgtech.cse.linkedindataextractor.processor.exception.EndpointRetiredException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInBlockedException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInRateLimitedException;
import psgtech.cse.linkedindataextractor.processor.exception.ProfileNotFoundException;
import psgtech.cse.linkedindataextractor.processor.exception.QueryRejectedException;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;
import psgtech.cse.linkedindataextractor.processor.exception.UpstreamUnavailableException;
import psgtech.cse.linkedindataextractor.processor.model.LinkedInSession;

/**
 * HTTP/2 Voyager client using java.net.http.HttpClient with Redirect.NEVER,
 * rest.li tuple encoding, and asymmetric status handling.
 */
@Component
public class VoyagerHttpClient {

    public static final String DEFAULT_VOYAGER_BASE = "https://www.linkedin.com/voyager/api";
    private static final String RESTLI_SAFE_CHARS = "(),:*~!";
    private static final Set<String> RESTLI_TUPLE_PARAMS = Set.of("variables");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String voyagerBaseUrl;
    private final String allowedHost;

    public VoyagerHttpClient(
            ObjectMapper objectMapper,
            @Value("${processor.voyager-base-url:" + DEFAULT_VOYAGER_BASE + "}") String voyagerBaseUrl) {
        this.objectMapper = objectMapper;
        this.voyagerBaseUrl = voyagerBaseUrl.endsWith("/")
                ? voyagerBaseUrl.substring(0, voyagerBaseUrl.length() - 1)
                : voyagerBaseUrl;
        this.allowedHost = URI.create(this.voyagerBaseUrl).getHost();
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_2)
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public Map<String, Object> getVoyager(String path, Map<String, String> params, LinkedInSession session) {
        String cleanPath = path.startsWith("/") ? path.substring(1) : path;
        String url = voyagerBaseUrl + "/" + cleanPath;
        if (params != null && !params.isEmpty()) {
            url += "?" + encodeParams(params);
        }
        URI uri = URI.create(url);
        if (allowedHost == null || !allowedHost.equalsIgnoreCase(uri.getHost())) {
            throw new SessionRejectedException("Refusing to send LinkedIn credentials to untrusted host");
        }

        HttpRequest.Builder req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .GET()
                .header("Accept", "application/vnd.linkedin.normalized+json+2.1")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", session.cookieHeader())
                .header("csrf-token", session.jsessionId())
                .header("User-Agent", session.userAgent())
                .header("x-li-lang", "en_US")
                .header("x-li-track", session.liTrackHeader())
                .header("x-restli-protocol-version", "2.0.0")
                .header("Referer", "https://www.linkedin.com/feed/")
                .header("sec-fetch-dest", "empty")
                .header("sec-fetch-mode", "cors")
                .header("sec-fetch-site", "same-origin");

        for (Map.Entry<String, String> hint : session.clientHints().entrySet()) {
            req.header(hint.getKey(), hint.getValue());
        }

        HttpResponse<String> response;
        try {
            response = httpClient.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new UpstreamUnavailableException("Interrupted while calling Voyager", ex);
        } catch (IOException ex) {
            throw new UpstreamUnavailableException("Network error while calling Voyager", ex);
        }

        int status = response.statusCode();
        if (status >= 300 && status < 400) {
            String location = response.headers().firstValue("Location").orElse("");
            throw redirectRejection(location);
        }
        if (status == 429) {
            throw new LinkedInRateLimitedException("Voyager returned HTTP 429");
        }
        if (status == 999) {
            throw new LinkedInBlockedException("Voyager returned HTTP 999 bot block");
        }
        if (status == 404) {
            throw new ProfileNotFoundException("Profile not found (HTTP 404)");
        }
        if (status == 410) {
            throw new EndpointRetiredException("Voyager endpoint retired (HTTP 410)");
        }
        if (status == 400) {
            throw new QueryRejectedException("Voyager rejected query (HTTP 400)");
        }
        if (status == 401 || status == 403) {
            throw new SessionRejectedException("Voyager rejected session (HTTP " + status + ")");
        }
        if (status < 200 || status >= 300) {
            throw new UpstreamUnavailableException("Voyager returned HTTP " + status);
        }

        try {
            return objectMapper.readValue(response.body(), MAP_TYPE);
        } catch (JacksonException ex) {
            throw new UpstreamUnavailableException("Invalid JSON from Voyager", ex);
        }
    }

    static String encodeParams(Map<String, String> params) {
        StringJoiner joiner = new StringJoiner("&");
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String encodedKey = percentEncode(entry.getKey(), "");
            String safe = RESTLI_TUPLE_PARAMS.contains(entry.getKey()) ? RESTLI_SAFE_CHARS : "";
            String encodedVal = percentEncode(entry.getValue(), safe);
            joiner.add(encodedKey + "=" + encodedVal);
        }
        return joiner.toString();
    }

    private static String percentEncode(String raw, String extraSafeChars) {
        String encoded = URLEncoder.encode(raw, StandardCharsets.UTF_8)
                .replace("+", "%20");
        if (extraSafeChars.isEmpty()) {
            return encoded;
        }
        String result = encoded;
        for (int i = 0; i < extraSafeChars.length(); i++) {
            char c = extraSafeChars.charAt(i);
            String pct = "%" + String.format("%02X", (int) c);
            result = result.replace(pct, String.valueOf(c));
        }
        return result;
    }

    private static SessionRejectedException redirectRejection(String location) {
        String target = location.toLowerCase(Locale.ROOT);
        if (target.contains("checkpoint") || target.contains("challenge")) {
            return new SessionRejectedException("LinkedIn redirected to security checkpoint");
        }
        if (target.contains("login") || target.contains("authwall") || target.contains("uas/")) {
            return new SessionRejectedException("LinkedIn redirected to login page");
        }
        return new SessionRejectedException("LinkedIn redirected request unexpectedly");
    }
}
