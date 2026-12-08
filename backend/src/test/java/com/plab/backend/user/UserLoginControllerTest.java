package com.plab.backend.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.plab.backend.user.dto.LoginRequest;
import jakarta.servlet.http.Cookie;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Import(UserLoginControllerTest.ProtectedTestController.class)
class UserLoginControllerTest {

    private static final String LOGIN = "/api/auth/login";
    private static final String ME = "/api/auth/me";
    private static final String LOGOUT = "/api/auth/logout";
    private static final String PROTECTED = "/api/test/login-session";
    private static final String ADMIN = "/api/admin/test/login-session";
    private static final String CSRF_COOKIE = "XSRF-TOKEN";
    private static final String CSRF_HEADER = "X-XSRF-TOKEN";

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @ParameterizedTest
    @EnumSource(User.Role.class)
    void loginSessionCookieWorksUntilLogout(User.Role role) throws Exception {
        LoginRequest account = createAccount(role);
        CookieManager cookies = new CookieManager();
        try (HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build()) {
            var csrf = client.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(csrf.statusCode()).isEqualTo(200);
            String token = objectMapper.readTree(csrf.body()).at("/data/token").asText();
            var login = client.send(HttpRequest.newBuilder(uri(LOGIN))
                            .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                            .header(CSRF_HEADER, token)
                            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(account)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(200);
            assertThat(login.headers().allValues("Set-Cookie"))
                    .anyMatch(value -> value.startsWith("JSESSIONID=") && value.contains("HttpOnly"));

            var me = client.send(HttpRequest.newBuilder(uri(ME)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(me.statusCode()).isEqualTo(200);
            var user = objectMapper.readTree(me.body()).at("/data/user");
            assertThat(user).isEqualTo(objectMapper.readTree(login.body()).at("/data/user"));
            assertThat(user.size()).isEqualTo(5);
            assertThat(user.path("email").asText()).isEqualTo(account.email());
            assertThat(user.path("role").asText()).isEqualTo(role.name());

            String sessionCookie = "JSESSIONID=" + cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals("JSESSIONID"))
                    .findFirst().orElseThrow().getValue();
            var renewedCsrf = client.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(renewedCsrf.statusCode()).isEqualTo(200);
            String renewedToken = objectMapper.readTree(renewedCsrf.body()).at("/data/token").asText();
            assertThat(renewedToken).isNotBlank().isNotEqualTo(token);

            var rejectedLogout = client.send(HttpRequest.newBuilder(uri(LOGOUT))
                            .POST(HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(rejectedLogout.statusCode()).isEqualTo(403);
            assertThat(objectMapper.readTree(rejectedLogout.body()).at("/error/code").asText())
                    .isEqualTo("csrf_invalid");
            assertThat(client.send(HttpRequest.newBuilder(uri(ME)).GET().build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode()).isEqualTo(200);

            var logout = client.send(HttpRequest.newBuilder(uri(LOGOUT))
                            .header(CSRF_HEADER, renewedToken)
                            .POST(HttpRequest.BodyPublishers.noBody()).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(logout.statusCode()).isEqualTo(204);
            assertThat(logout.body()).isEmpty();
            assertThat(logout.headers().allValues("Set-Cookie"))
                    .anyMatch(value -> value.startsWith("JSESSIONID=") && value.contains("Max-Age=0"))
                    .anyMatch(value -> value.startsWith("XSRF-TOKEN=") && value.contains("Max-Age=0"));
            assertThat(cookies.getCookieStore().getCookies())
                    .noneMatch(cookie -> cookie.getName().equals("JSESSIONID"));

            var staleSession = client.send(HttpRequest.newBuilder(uri(ME)).header("Cookie", sessionCookie)
                            .GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(staleSession.statusCode()).isEqualTo(401);
            assertThat(objectMapper.readTree(staleSession.body()).at("/error/code").asText())
                    .isEqualTo("unauthorized");
        }
    }

    @Test
    void currentUserWithoutSessionReturnsUnauthorized() throws Exception {
        mockMvc.perform(get(ME))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("unauthorized"))
                .andExpect(jsonPath("$.error.fields").doesNotExist());
    }

    @ParameterizedTest
    @EnumSource(User.Role.class)
    void loginRotatesSessionAndCsrfAndPreservesDatabaseAuthority(User.Role role) throws Exception {
        LoginRequest account = createAccount(role);
        MockHttpSession anonymousSession = new MockHttpSession();
        String oldSessionId = anonymousSession.getId();
        Cookie oldCsrf = csrfCookie();

        MockHttpSession session = (MockHttpSession) mockMvc.perform(withCsrf(loginPost(account), oldCsrf)
                        .session(anonymousSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.*", hasSize(5)))
                .andExpect(jsonPath("$.data.user.email").value(account.email()))
                .andExpect(jsonPath("$.data.user.role").value(role.name()))
                .andExpect(cookie().maxAge(CSRF_COOKIE, 0))
                .andReturn().getRequest().getSession(false);

        assertThat(session).isNotNull();
        assertThat(session.getId()).isNotEqualTo(oldSessionId);
        mockMvc.perform(get(PROTECTED).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(account.email()));
        mockMvc.perform(get(PROTECTED)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(ADMIN).session(session))
                .andExpect(status().is(role == User.Role.ADMIN ? 200 : 403));

        Cookie renewedCsrf = csrfCookie(get("/api/auth/csrf").session(session));
        assertThat(renewedCsrf.getValue()).isNotEqualTo(oldCsrf.getValue());
        mockMvc.perform(loginPost(account).session(session).cookie(renewedCsrf)
                        .header(CSRF_HEADER, oldCsrf.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
    }

    @Test
    void unknownEmailAndWrongPasswordReturnSameErrorWithoutAuthentication() throws Exception {
        LoginRequest account = createAccount(User.Role.USER);
        LoginRequest unknownEmail = new LoginRequest(UUID.randomUUID() + "@example.com", account.password(), "USER");
        LoginRequest wrongPassword = new LoginRequest(account.email(), UUID.randomUUID().toString(), "ADMIN");

        expectAnonymousFailure(loginPost(unknownEmail), 401, "user_invalid_credentials");
        expectAnonymousFailure(loginPost(wrongPassword), 401, "user_invalid_credentials");
    }

    @Test
    void validCredentialsWithWrongRoleDoNotAuthenticate() throws Exception {
        LoginRequest account = createAccount(User.Role.USER);
        expectAnonymousFailure(loginPost(new LoginRequest(account.email(), account.password(), "ADMIN")),
                403, "user_login_role_mismatch");
    }

    @Test
    void invalidRequestsDoNotAuthenticate() throws Exception {
        LoginRequest account = createAccount(User.Role.USER);
        expectAnonymousFailure(loginPost(new LoginRequest(account.email(), account.password(), null)),
                400, "invalid_input");
        expectAnonymousFailure(loginPost(new LoginRequest(account.email(), account.password(), "OTHER")),
                400, "invalid_input");
        expectAnonymousFailure(loginPost(Map.of("email", account.email(), "password", account.password(),
                "expected_role", 0)), 400, "invalid_input");
        expectAnonymousFailure(loginPost(Map.of("email", account.email(), "password", account.password(),
                "expected_role", "USER", "role", "ADMIN")), 400, "invalid_input");
    }

    @Test
    void missingCsrfHeaderDoesNotAuthenticate() throws Exception {
        LoginRequest account = createAccount(User.Role.USER);
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(loginPost(account).session(session).cookie(csrfCookie()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("csrf_invalid"));
        mockMvc.perform(get(PROTECTED).session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void alreadyAuthenticatedLoginKeepsOriginalIdentity() throws Exception {
        LoginRequest original = createAccount(User.Role.USER);
        LoginRequest other = createAccount(User.Role.ADMIN);
        MockHttpSession session = (MockHttpSession) mockMvc.perform(withCsrf(loginPost(original), csrfCookie()))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);

        assertThat(session).isNotNull();
        String originalSessionId = session.getId();
        mockMvc.perform(withCsrf(loginPost(other), csrfCookie()).session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("user_already_authenticated"));
        assertThat(session.getId()).isEqualTo(originalSessionId);
        mockMvc.perform(get(PROTECTED).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(original.email()));
    }

    private void expectAnonymousFailure(MockHttpServletRequestBuilder request, int statusCode, String error)
            throws Exception {
        MockHttpSession session = new MockHttpSession();
        String sessionId = session.getId();
        mockMvc.perform(withCsrf(request, csrfCookie()).session(session))
                .andExpect(status().is(statusCode))
                .andExpect(jsonPath("$.error.code").value(error));
        assertThat(session.getId()).isEqualTo(sessionId);
        mockMvc.perform(get(PROTECTED).session(session)).andExpect(status().isUnauthorized());
    }

    private LoginRequest createAccount(User.Role role) {
        String email = UUID.randomUUID() + "@example.com";
        String password = UUID.randomUUID().toString();
        jdbcTemplate.update("""
                INSERT INTO users (email, password, name, role, created_at, updated_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, email, passwordEncoder.encode(password), "Login User", role.name());
        return new LoginRequest(email, password, role.name());
    }

    private MockHttpServletRequestBuilder loginPost(Object body) throws Exception {
        return post(LOGIN).contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsBytes(body));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request, Cookie csrf) {
        return request.cookie(csrf).header(CSRF_HEADER, csrf.getValue());
    }

    private Cookie csrfCookie() throws Exception {
        return csrfCookie(get("/api/auth/csrf"));
    }

    private Cookie csrfCookie(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(cookie().exists(CSRF_COOKIE));
        return result.andReturn().getResponse().getCookie(CSRF_COOKIE);
    }

    @TestComponent
    @RestController
    static class ProtectedTestController {

        @GetMapping({PROTECTED, ADMIN})
        Map<String, String> identity(Principal principal) {
            return Map.of("email", principal.getName());
        }
    }
}
