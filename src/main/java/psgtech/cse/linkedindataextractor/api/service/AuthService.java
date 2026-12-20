package psgtech.cse.linkedindataextractor.api.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.AuthResponse;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.LoginRequest;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.SetupRequest;
import psgtech.cse.linkedindataextractor.api.security.JwtService;
import psgtech.cse.linkedindataextractor.api.security.JwtService.JwtPrincipal;
import psgtech.cse.linkedindataextractor.api.security.PostgresRateLimiter;
import psgtech.cse.linkedindataextractor.api.security.PostgresSessionService;
import psgtech.cse.linkedindataextractor.api.security.SecurityProperties;
import psgtech.cse.linkedindataextractor.core.domain.Admin;
import psgtech.cse.linkedindataextractor.core.exception.ConflictException;
import psgtech.cse.linkedindataextractor.core.exception.UnauthorizedException;
import psgtech.cse.linkedindataextractor.core.repository.AdminRepository;

@Service
public class AuthService {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final PostgresSessionService sessionService;
    private final PostgresRateLimiter rateLimiter;
    private final SecurityProperties properties;

    public AuthService(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            PostgresSessionService sessionService,
            PostgresRateLimiter rateLimiter,
            SecurityProperties properties) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.sessionService = sessionService;
        this.rateLimiter = rateLimiter;
        this.properties = properties;
    }

    @Transactional
    public AuthResponse setup(SetupRequest request, String bootstrapToken, String clientIp) {
        rateLimiter.enforceLimit(
                "lpe:rl:setup:" + clientIp,
                properties.getAuthRateLimitMaxAttempts(),
                properties.getAuthRateLimitWindowSeconds());

        String expectedToken = properties.getBootstrapSetupToken();
        if (expectedToken != null && !expectedToken.isBlank()) {
            if (bootstrapToken == null || !MessageDigest.isEqual(
                    expectedToken.getBytes(StandardCharsets.UTF_8),
                    bootstrapToken.getBytes(StandardCharsets.UTF_8))) {
                throw new UnauthorizedException("INVALID_BOOTSTRAP_TOKEN", "Invalid bootstrap setup token");
            }
        }

        if (adminRepository.existsById(1)) {
            throw new ConflictException("ADMIN_ALREADY_EXISTS", "Admin account is already configured");
        }

        String hash = passwordEncoder.encode(request.password());
        try {
            adminRepository.saveAndFlush(new Admin(request.userName().trim(), hash));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("ADMIN_ALREADY_EXISTS", "Admin account is already configured");
        }
        return new AuthResponse(request.userName().trim(), "Admin setup completed");
    }

    public LoginResult login(LoginRequest request, String clientIp) {
        rateLimiter.enforceLimit(
                "lpe:rl:login:ip:" + clientIp,
                properties.getAuthRateLimitMaxAttempts(),
                properties.getAuthRateLimitWindowSeconds());
        rateLimiter.enforceLimit(
                "lpe:rl:login:user:" + request.userName().trim().toLowerCase(),
                properties.getAuthRateLimitMaxAttempts(),
                properties.getAuthRateLimitWindowSeconds());

        Admin admin = adminRepository.findByUserName(request.userName().trim())
                .orElseThrow(() -> new UnauthorizedException("INVALID_CREDENTIALS", "Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), admin.getPassword())) {
            throw new UnauthorizedException("INVALID_CREDENTIALS", "Invalid username or password");
        }

        String sessionId = UUID.randomUUID().toString();
        sessionService.createSession(sessionId, admin.getUserName());
        String jwt = jwtService.issueToken(sessionId, admin.getUserName());
        ResponseCookie cookie = buildSessionCookie(jwt, properties.getJwtExpirationSeconds());

        return new LoginResult(new AuthResponse(admin.getUserName(), "Logged in"), cookie);
    }

    public ResponseCookie logout(JwtPrincipal principal) {
        if (principal != null) {
            sessionService.revokeSession(principal.sessionId());
        }
        return buildSessionCookie("", 0);
    }

    private ResponseCookie buildSessionCookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(properties.getCookieName(), value)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path("/")
                .maxAge(maxAgeSeconds)
                .build();
    }

    public record LoginResult(AuthResponse response, ResponseCookie cookie) {
    }
}
