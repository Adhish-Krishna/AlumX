package psgtech.cse.linkedindataextractor.api.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import psgtech.cse.linkedindataextractor.core.exception.BadRequestException;

/**
 * Strict LinkedIn profile URL parser and canonical slug extractor.
 * Rejects userinfo (@), non-https schemes, custom ports, lookalike hosts, and invalid paths.
 */
public final class LinkedInUrlValidator {

    private static final Pattern PATH_PATTERN = Pattern.compile("^/in/([A-Za-z0-9-]{1,120})/?$");
    private static final Pattern SLUG_PATTERN = Pattern.compile("^[A-Za-z0-9-]{1,120}$");

    private LinkedInUrlValidator() {
    }

    public static String extractCanonicalSlug(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "LinkedIn URL must not be blank");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "Malformed LinkedIn URL");
        }

        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "LinkedIn URL must use https");
        }
        if (uri.getRawUserInfo() != null || uri.getUserInfo() != null) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "LinkedIn URL must not contain userinfo");
        }
        if (uri.getPort() != -1) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "LinkedIn URL must not specify a custom port");
        }
        String host = uri.getHost();
        if (host == null || (!host.equalsIgnoreCase("www.linkedin.com") && !host.equalsIgnoreCase("linkedin.com"))) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "Host must be www.linkedin.com or linkedin.com");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "LinkedIn URL must not contain query or fragment");
        }
        String path = uri.getPath();
        if (path == null) {
            throw new BadRequestException("INVALID_LINKEDIN_URL", "Invalid LinkedIn profile path");
        }
        Matcher matcher = PATH_PATTERN.matcher(path);
        if (!matcher.matches()) {
            throw new BadRequestException(
                    "INVALID_LINKEDIN_URL",
                    "LinkedIn URL path must match /in/<username>");
        }
        return matcher.group(1).toLowerCase(Locale.ROOT);
    }

    public static String validateAndNormalizeSlug(String slug) {
        if (slug == null || !SLUG_PATTERN.matcher(slug).matches()) {
            throw new BadRequestException("INVALID_PROFILE_ID", "Invalid profile slug format");
        }
        return slug.toLowerCase(Locale.ROOT);
    }
}
