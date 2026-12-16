package psgtech.cse.linkedindataextractor.api.security;

import java.util.Arrays;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.security")
public class SecurityProperties {

    private String jwtSecret;
    private long jwtExpirationSeconds = 86400;
    private String cookieName = "lpe_session";
    private boolean cookieSecure = true;
    private String cookieSameSite = "None";
    private String bootstrapSetupToken = "";
    private String aesMasterKey;
    private String allowedOrigins = "http://localhost:5173";
    private String alumniFrontendOrigin = "http://localhost:3000";
    private int authRateLimitMaxAttempts = 10;
    private int authRateLimitWindowSeconds = 300;

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public long getJwtExpirationSeconds() {
        return jwtExpirationSeconds;
    }

    public void setJwtExpirationSeconds(long jwtExpirationSeconds) {
        this.jwtExpirationSeconds = jwtExpirationSeconds;
    }

    public String getCookieName() {
        return cookieName;
    }

    public void setCookieName(String cookieName) {
        this.cookieName = cookieName;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public String getCookieSameSite() {
        return cookieSameSite;
    }

    public void setCookieSameSite(String cookieSameSite) {
        this.cookieSameSite = cookieSameSite;
    }

    public String getBootstrapSetupToken() {
        return bootstrapSetupToken;
    }

    public void setBootstrapSetupToken(String bootstrapSetupToken) {
        this.bootstrapSetupToken = bootstrapSetupToken;
    }

    public String getAesMasterKey() {
        return aesMasterKey;
    }

    public void setAesMasterKey(String aesMasterKey) {
        this.aesMasterKey = aesMasterKey;
    }

    public String getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(String allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public String getAlumniFrontendOrigin() {
        return alumniFrontendOrigin;
    }

    public void setAlumniFrontendOrigin(String alumniFrontendOrigin) {
        this.alumniFrontendOrigin = alumniFrontendOrigin;
    }

    public int getAuthRateLimitMaxAttempts() {
        return authRateLimitMaxAttempts;
    }

    public void setAuthRateLimitMaxAttempts(int authRateLimitMaxAttempts) {
        this.authRateLimitMaxAttempts = authRateLimitMaxAttempts;
    }

    public int getAuthRateLimitWindowSeconds() {
        return authRateLimitWindowSeconds;
    }

    public void setAuthRateLimitWindowSeconds(int authRateLimitWindowSeconds) {
        this.authRateLimitWindowSeconds = authRateLimitWindowSeconds;
    }

    public List<String> getAllowedOriginList() {
        return parseOrigins(allowedOrigins);
    }

    public List<String> getAlumniOriginList() {
        return parseOrigins(alumniFrontendOrigin);
    }

    private static List<String> parseOrigins(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
