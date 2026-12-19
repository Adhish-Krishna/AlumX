package psgtech.cse.linkedindataextractor.api.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.AuthResponse;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.LoginRequest;
import psgtech.cse.linkedindataextractor.api.dto.AuthDtos.SetupRequest;
import psgtech.cse.linkedindataextractor.api.security.JwtService.JwtPrincipal;
import psgtech.cse.linkedindataextractor.api.service.AuthService;
import psgtech.cse.linkedindataextractor.api.service.AuthService.LoginResult;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/setup")
    public ResponseEntity<AuthResponse> setup(
            @Valid @RequestBody SetupRequest request,
            @RequestHeader(value = "X-Bootstrap-Token", required = false) String bootstrapToken,
            HttpServletRequest httpRequest) {
        AuthResponse response = authService.setup(request, bootstrapToken, extractClientIp(httpRequest));
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest) {
        LoginResult result = authService.login(request, extractClientIp(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, result.cookie().toString())
                .body(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<AuthResponse> logout(@AuthenticationPrincipal JwtPrincipal principal) {
        ResponseCookie clearedCookie = authService.logout(principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearedCookie.toString())
                .body(new AuthResponse(principal != null ? principal.username() : null, "Logged out"));
    }

    @GetMapping("/me")
    public ResponseEntity<AuthResponse> me(@AuthenticationPrincipal JwtPrincipal principal) {
        return ResponseEntity.ok(new AuthResponse(principal.username(), "Authenticated"));
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf() {
        return ResponseEntity.noContent().build();
    }

    private static String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
