package com.alumx.linkedindataextractor.api.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {

    private final JwtCookieAuthenticationFilter jwtFilter;
    private final SecurityProperties properties;

    public SecurityConfig(JwtCookieAuthenticationFilter jwtFilter, SecurityProperties properties) {
        this.jwtFilter = jwtFilter;
        this.properties = properties;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfRepo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepo.setCookieCustomizer(cookie -> cookie
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path("/"));

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepo)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                        .ignoringRequestMatchers("/auth/setup", "/auth/login", "/worker/**"))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/auth/csrf").permitAll()
                        .requestMatchers("/actuator/**").denyAll()
                        .requestMatchers(HttpMethod.POST, "/auth/setup", "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.POST, "/worker/register", "/worker/lease", "/worker/submit", "/worker/disconnect").permitAll()
                        .requestMatchers(HttpMethod.GET, "/profile", "/profile/search", "/profile/stats").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpStatus.UNAUTHORIZED.value());
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write("{\"error\":\"UNAUTHORIZED\",\"message\":\"Authentication required\"}");
                        })
                        .accessDeniedHandler((req, res, accessEx) -> {
                            res.setStatus(HttpStatus.FORBIDDEN.value());
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.getWriter().write("{\"error\":\"FORBIDDEN\",\"message\":\"Access denied\"}");
                        }))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

        // Separate public alumni display origin (+ admin origin) for GET /profile
        CorsConfiguration profileCors = new CorsConfiguration();
        List<String> profileOrigins = new ArrayList<>(properties.getAllowedOriginList());
        for (String alumniOrigin : properties.getAlumniOriginList()) {
            if (!profileOrigins.contains(alumniOrigin)) {
                profileOrigins.add(alumniOrigin);
            }
        }
        profileCors.setAllowedOrigins(profileOrigins);
        profileCors.setAllowedMethods(List.of("GET", "OPTIONS"));
        profileCors.setAllowedHeaders(List.of("Content-Type", "Accept"));
        profileCors.setAllowCredentials(false);
        source.registerCorsConfiguration("/profile", profileCors);
        source.registerCorsConfiguration("/profile/search", profileCors);
        source.registerCorsConfiguration("/profile/stats", profileCors);

        // Allow Chrome / Firefox browser extension origins to call token-protected /worker/** endpoints
        CorsConfiguration workerCors = new CorsConfiguration();
        workerCors.setAllowedOriginPatterns(List.of("chrome-extension://*", "moz-extension://*"));
        workerCors.setAllowedMethods(List.of("POST", "OPTIONS"));
        workerCors.setAllowedHeaders(List.of("Content-Type", "Accept", "Authorization"));
        workerCors.setExposedHeaders(List.of("X-Alumx-Limit-Reached"));
        workerCors.setAllowCredentials(false);
        source.registerCorsConfiguration("/worker/**", workerCors);

        // Strict admin origin allowlist for all other endpoints
        CorsConfiguration adminCors = new CorsConfiguration();
        adminCors.setAllowedOrigins(properties.getAllowedOriginList());
        adminCors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        adminCors.setAllowedHeaders(List.of("Content-Type", "Accept", "X-XSRF-TOKEN", "X-Bootstrap-Token"));
        adminCors.setAllowCredentials(true);
        source.registerCorsConfiguration("/**", adminCors);

        return source;
    }

    private static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
            xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String headerValue = request.getHeader(csrfToken.getHeaderName());
            return (StringUtils.hasText(headerValue) ? plain : xor).resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
