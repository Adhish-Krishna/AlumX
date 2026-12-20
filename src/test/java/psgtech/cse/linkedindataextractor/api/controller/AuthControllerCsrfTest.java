package psgtech.cse.linkedindataextractor.api.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import psgtech.cse.linkedindataextractor.api.security.JwtCookieAuthenticationFilter;
import psgtech.cse.linkedindataextractor.api.security.JwtService;
import psgtech.cse.linkedindataextractor.api.security.PostgresSessionService;
import psgtech.cse.linkedindataextractor.api.security.SecurityConfig;
import psgtech.cse.linkedindataextractor.api.security.SecurityProperties;
import psgtech.cse.linkedindataextractor.api.service.AuthService;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtCookieAuthenticationFilter.class})
class AuthControllerCsrfTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private PostgresSessionService sessionService;

    @MockitoBean
    private SecurityProperties securityProperties;

    @BeforeEach
    void setUp() {
        Mockito.when(securityProperties.getCookieName()).thenReturn("lpe_session");
        Mockito.when(securityProperties.isCookieSecure()).thenReturn(false);
        Mockito.when(securityProperties.getCookieSameSite()).thenReturn("Lax");
        Mockito.when(securityProperties.getAllowedOriginList()).thenReturn(java.util.List.of("http://localhost:5173"));
        Mockito.when(securityProperties.getAlumniOriginList()).thenReturn(java.util.List.of("http://localhost:3000"));
        Mockito.when(authService.logout(Mockito.any())).thenReturn(ResponseCookie.from("lpe_session", "").maxAge(0).path("/").build());
    }

    @Test
    void csrfEndpointIssuesXsrfCookieAndAllowsSubsequentPost() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/auth/csrf"))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("XSRF-TOKEN=")))
                .andReturn();

        Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");

        mockMvc.perform(post("/auth/logout")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isUnauthorized());
    }
}
