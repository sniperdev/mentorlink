package com.sniperdev.mentorlink_backend;

import com.sniperdev.mentorlink_backend.users.model.User;
import com.sniperdev.mentorlink_backend.users.model.UserRole;
import com.sniperdev.mentorlink_backend.users.model.UserStatus;
import com.sniperdev.mentorlink_backend.users.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class SessionSecurityIntegrationTest {

    private static final String PASSWORD = "password123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void sessionCookieAuthenticatesProtectedEndpoint() throws Exception {
        String email = randomEmail();
        Cookie session = register(email);

        // anonymous: 401, logged in STUDENT: 403
        mockMvc.perform(createSubject()).andExpect(status().isUnauthorized());
        mockMvc.perform(createSubject().cookie(session)).andExpect(status().isForbidden());
        assertThat(sessionRows(email)).isEqualTo(1);
    }

    @Test
    void roleChangeInDatabaseIsVisibleWithoutLoggingInAgain() throws Exception {
        String email = randomEmail();
        Cookie session = register(email);

        updateUser(email, user -> user.setRole(UserRole.ADMIN));

        mockMvc.perform(createSubject().cookie(session)).andExpect(status().isCreated());
    }

    @Test
    void blockedAccountLosesItsSession() throws Exception {
        String email = randomEmail();
        Cookie session = register(email);

        updateUser(email, user -> user.setStatus(UserStatus.BLOCKED));

        mockMvc.perform(createSubject().cookie(session)).andExpect(status().isUnauthorized());
        assertThat(sessionRows(email)).isZero();
    }

    @Test
    void logoutInvalidatesTheSession() throws Exception {
        String email = randomEmail();
        Cookie session = register(email);

        mockMvc.perform(post("/api/v1/auth/logout").cookie(session).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(createSubject().cookie(session)).andExpect(status().isUnauthorized());
        assertThat(sessionRows(email)).isZero();
    }

    @Test
    void loginCreatesSessionAndRejectsWrongPassword() throws Exception {
        String email = randomEmail();
        register(email);

        mockMvc.perform(login(email, "wrong-password").with(csrf()))
                .andExpect(status().isUnauthorized());

        Cookie session = mockMvc.perform(login(email, PASSWORD).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.roles[0]").value("STUDENT"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn().getResponse().getCookie("SESSION");

        assertThat(session).isNotNull();
        mockMvc.perform(createSubject().cookie(session)).andExpect(status().isForbidden());
    }

    @Test
    void stateChangingRequestWithoutCsrfTokenIsForbidden() throws Exception {
        mockMvc.perform(login(randomEmail(), PASSWORD)).andExpect(status().isForbidden());
    }

    // No .with(csrf()) here: it bypasses the real cookie and header. It also leaves the
    // test token repository in the shared CsrfFilter, hence the fresh context.
    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void csrfTokenFromCookieIsAcceptedInHeader() throws Exception {
        Cookie xsrf = mockMvc.perform(get("/api/v1/subjects"))
                .andReturn().getResponse().getCookie("XSRF-TOKEN");

        assertThat(xsrf).isNotNull();
        assertThat(xsrf.isHttpOnly()).isFalse();

        mockMvc.perform(login(randomEmail(), PASSWORD)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", "wrong-token"))
                .andExpect(status().isForbidden());

        // 401 means the request passed the CSRF check and reached authentication
        mockMvc.perform(login(randomEmail(), PASSWORD)
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsCurrentUserOnlyWithSession() throws Exception {
        String email = randomEmail();
        Cookie session = register(email);

        mockMvc.perform(get("/api/v1/auth/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().string(""));
    }

    @Test
    void blockedAccountCannotLogIn() throws Exception {
        String email = randomEmail();
        register(email);
        updateUser(email, user -> user.setStatus(UserStatus.BLOCKED));

        var result = mockMvc.perform(login(email, PASSWORD).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""))
                .andReturn();
        assertThat(result.getResponse().getCookie("SESSION")).isNull();

        // a wrong password must not reveal that the account is blocked
        mockMvc.perform(login(email, "wrong-password").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void emailIsNormalizedAndDuplicateIsRejected() throws Exception {
        String email = randomEmail();
        register("  " + email.toUpperCase() + " ");

        mockMvc.perform(login(email, PASSWORD).with(csrf())).andExpect(status().isOk());
        mockMvc.perform(registration(email, PASSWORD))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void passwordOutsideLimitsIsRejected() throws Exception {
        mockMvc.perform(registration(randomEmail(), "short"))
                .andExpect(status().isBadRequest());
        // 40 characters, but 80 bytes
        mockMvc.perform(registration(randomEmail(), "ą".repeat(40)))
                .andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder registration(String email, String password) {
        return post("/api/v1/auth/register")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s","firstName":"John","lastName":"Doe"}
                        """.formatted(email, password));
    }

    private Cookie register(String email) throws Exception {
        Cookie session = mockMvc.perform(registration(email, PASSWORD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getCookie("SESSION");

        assertThat(session).isNotNull();
        return session;
    }

    private MockHttpServletRequestBuilder login(String email, String password) {
        return post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password));
    }

    // ADMIN-only endpoint, so the status shows both who is logged in and with which role
    private MockHttpServletRequestBuilder createSubject() {
        return post("/api/v1/subjects")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name":"%s"}
                        """.formatted(UUID.randomUUID()));
    }

    private void updateUser(String email, Consumer<User> change) {
        User user = userRepository.findByEmail(email).orElseThrow();
        change.accept(user);
        userRepository.save(user);
    }

    private int sessionRows(String email) {
        UUID userId = userRepository.findByEmail(email).orElseThrow().getId();
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM spring_session WHERE principal_name = ?",
                Integer.class,
                userId.toString());
    }

    private static String randomEmail() {
        return UUID.randomUUID() + "@example.com";
    }
}
