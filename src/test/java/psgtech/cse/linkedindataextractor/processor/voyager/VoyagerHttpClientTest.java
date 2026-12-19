package psgtech.cse.linkedindataextractor.processor.voyager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import tools.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInBlockedException;
import psgtech.cse.linkedindataextractor.processor.exception.LinkedInRateLimitedException;
import psgtech.cse.linkedindataextractor.processor.exception.ProfileNotFoundException;
import psgtech.cse.linkedindataextractor.processor.exception.SessionRejectedException;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile;
import psgtech.cse.linkedindataextractor.processor.model.LinkedInSession;

class VoyagerHttpClientTest {

    private HttpServer server;
    private VoyagerHttpClient client;
    private LinkedInSession session;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/voyager/api";
        client = new VoyagerHttpClient(new ObjectMapper(), baseUrl);
        session = LinkedInSession.fromAccount(
                "li_at=abc123; JSESSIONID=\"ajax:987654\"",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/140.0.0.0 Safari/537.36");
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void encodesRestLiVariablesAndProfileUrnCorrectly() {
        String encoded = VoyagerHttpClient.encodeParams(Map.of(
                "variables", "(vanityName:ada-lovelace)",
                "profileUrn", "urn:li:fsd_profile:ACoAA123"));
        assertThat(encoded).contains("variables=(vanityName:ada-lovelace)");
        assertThat(encoded).contains("profileUrn=urn%3Ali%3Afsd_profile%3AACoAA123");
    }

    @Test
    void mapsAsymmetricStatusCodesAndNeverFollowsRedirects() {
        server.createContext("/voyager/api/rate-limit", exchange -> respond(exchange, 429, "{}"));
        server.createContext("/voyager/api/block", exchange -> respond(exchange, 999, "{}"));
        server.createContext("/voyager/api/not-found", exchange -> respond(exchange, 404, "{}"));
        server.createContext("/voyager/api/redirect", exchange -> {
            exchange.getResponseHeaders().add("Location", "https://www.linkedin.com/checkpoint/challenge");
            respond(exchange, 302, "");
        });

        assertThatThrownBy(() -> client.getVoyager("rate-limit", Map.of(), session))
                .isInstanceOf(LinkedInRateLimitedException.class);
        assertThatThrownBy(() -> client.getVoyager("block", Map.of(), session))
                .isInstanceOf(LinkedInBlockedException.class);
        assertThatThrownBy(() -> client.getVoyager("not-found", Map.of(), session))
                .isInstanceOf(ProfileNotFoundException.class);
        assertThatThrownBy(() -> client.getVoyager("redirect", Map.of(), session))
                .isInstanceOf(SessionRejectedException.class)
                .hasMessageContaining("checkpoint");
    }

    @Test
    void sendsAuthHeadersAndFallsBackFromDashToProfileViewOn410() {
        AtomicReference<String> capturedCsrf = new AtomicReference<>();
        server.createContext("/voyager/api/identity/dash/profiles", exchange -> {
            capturedCsrf.set(exchange.getRequestHeaders().getFirst("csrf-token"));
            respond(exchange, 410, "{}");
        });
        server.createContext("/voyager/api/identity/profiles/ada/profileView", exchange -> {
            String json = """
                    {
                      "profile": {
                        "firstName": "Ada",
                        "lastName": "Lovelace",
                        "miniProfile": { "publicIdentifier": "ada" }
                      },
                      "positionView": {
                        "elements": [
                          { "title": "Mathematician", "companyName": "Analytical Engine Lab" }
                        ]
                      },
                      "educationView": {
                        "elements": [
                          {
                            "schoolName": "PSG College of Technology",
                            "degreeName": "B.E.",
                            "fieldOfStudy": "Computer Science",
                            "timePeriod": { "startDate": { "year": 2020 }, "endDate": { "year": 2024 } }
                          }
                        ]
                      }
                    }
                    """;
            respond(exchange, 200, json);
        });

        VoyagerProfileFetcher fetcher = new VoyagerProfileFetcher(client);
        ExtractedProfile profile = fetcher.fetch("ada", session);

        assertThat(capturedCsrf.get()).isEqualTo("ajax:987654");
        assertThat(profile.fullName()).isEqualTo("Ada Lovelace");
        assertThat(profile.filterMatched()).isNull();
        assertThat(profile.educations()).isNotEmpty();
        assertThat(profile.graduationYear()).isEqualTo(2024);
        assertThat(profile.positions()).hasSize(1);
        assertThat(profile.positions().getFirst().company()).isEqualTo("Analytical Engine Lab");
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, int code, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            exchange.getResponseBody().write(bytes);
        }
        exchange.close();
    }
}
