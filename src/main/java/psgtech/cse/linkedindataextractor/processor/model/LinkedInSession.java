package psgtech.cse.linkedindataextractor.processor.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;

/**
 * Validated LinkedIn session credentials and matching Chromium client headers.
 */
public record LinkedInSession(
        String liAt,
        String jsessionId,
        String cookieHeader,
        String userAgent,
        double timezoneOffset) {

    public static final String DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";

    private static final int MAX_USER_AGENT_LENGTH = 400;
    private static final Pattern CHROME_VERSION_RE = Pattern.compile("Chrome/(\\d+)");

    public static LinkedInSession fromAccount(String rawCookie, String rawUserAgent) {
        if (rawCookie == null || rawCookie.isBlank()) {
            throw new SessionRejectedException("LinkedIn account cookie is empty");
        }
        String cookie = rawCookie.trim();
        String liAt = null;
        String jsessionId = null;
        for (String part : cookie.split(";")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String name = trimmed.substring(0, eq).trim();
            String value = trimmed.substring(eq + 1).trim();
            if ("li_at".equals(name) && !value.isEmpty()) {
                liAt = unquote(value);
            } else if ("JSESSIONID".equals(name) && !value.isEmpty()) {
                jsessionId = unquote(value);
            }
        }
        if (liAt == null || jsessionId == null) {
            throw new SessionRejectedException("Cookie must include both li_at and JSESSIONID");
        }
        return new LinkedInSession(liAt, jsessionId, cookie, cleanUserAgent(rawUserAgent), 5.5);
    }

    public static String cleanUserAgent(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_USER_AGENT;
        }
        StringBuilder sb = new StringBuilder();
        String trimmed = raw.trim();
        for (int i = 0; i < trimmed.length() && sb.length() < MAX_USER_AGENT_LENGTH; i++) {
            char c = trimmed.charAt(i);
            if (c >= ' ' && c <= '~') {
                sb.append(c);
            }
        }
        return sb.isEmpty() ? DEFAULT_USER_AGENT : sb.toString();
    }

    public Map<String, String> clientHints() {
        Matcher matcher = CHROME_VERSION_RE.matcher(userAgent);
        if (!matcher.find()) {
            return Map.of();
        }
        String version = matcher.group(1);
        String brand = userAgent.contains("Edg/") ? "Microsoft Edge" : "Google Chrome";
        Map<String, String> hints = new LinkedHashMap<>();
        hints.put("sec-ch-ua", "\"Chromium\";v=\"" + version + "\", \"Not=A?Brand\";v=\"24\", \""
                + brand + "\";v=\"" + version + "\"");
        hints.put("sec-ch-ua-mobile", userAgent.contains("Mobile") ? "?1" : "?0");
        hints.put("sec-ch-ua-platform", "\"" + platformOf(userAgent) + "\"");
        return hints;
    }

    public String liTrackHeader() {
        long whole = (long) timezoneOffset;
        String offsetStr = (whole == timezoneOffset) ? Long.toString(whole) : Double.toString(timezoneOffset);
        return "{\"clientVersion\":\"1.13.0\",\"osName\":\"web\",\"timezoneOffset\":"
                + offsetStr + ",\"deviceFormFactor\":\"DESKTOP\",\"mpName\":\"voyager-web\"}";
    }

    public static String platformOf(String ua) {
        if (ua.contains("Windows")) return "Windows";
        if (ua.contains("Macintosh")) return "macOS";
        if (ua.contains("Android")) return "Android";
        if (ua.contains("CrOS")) return "Chrome OS";
        if (ua.contains("Linux")) return "Linux";
        return "Unknown";
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }
}
