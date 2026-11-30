package com.eventsphere.integration;

import com.eventsphere.entity.enums.UserStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.JwtService;
import com.eventsphere.service.AuditActions;
import com.eventsphere.support.AbstractIntegrationTest;
import com.eventsphere.support.TestProperties;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthIT extends AbstractIntegrationTest {

    private JsonNode register(String email) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"fullName\":\"New Customer\"}";
        return read(mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.roles[0]").value("CUSTOMER"))
                .andReturn());
    }

    private JsonNode login(String email, String password, int expectedStatus) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        return read(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(expectedStatus)).andReturn());
    }

    private String email() {
        return "auth-" + UUID.randomUUID() + "@test.dev";
    }

    @Test
    void registrationStoresHashedPasswordAndReturnsTokens() throws Exception {
        String email = email();
        JsonNode response = register(email);
        assertTrue(response.get("accessToken").asText().length() > 20);
        assertTrue(response.get("refreshToken").asText().length() > 20);

        String hash = jdbc.queryForObject("SELECT password_hash FROM users WHERE email = ?", String.class, email);
        assertNotEquals(PASSWORD, hash);
        assertTrue(hash.startsWith("$2"), "BCrypt hash expected");
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        String email = email();
        register(email);
        String body = "{\"email\":\"" + email.toUpperCase() + "\",\"password\":\"" + PASSWORD + "\",\"fullName\":\"Again\"}";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void invalidRegistrationInputReturnsFieldViolations() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"weak\",\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.violations.length()").value(3));
    }

    @Test
    void loginSucceedsWithCorrectPasswordAndFailsGenericallyOtherwise() throws Exception {
        String email = email();
        register(email);
        JsonNode ok = login(email, PASSWORD, 200);
        assertEquals("Bearer", ok.get("tokenType").asText());

        JsonNode wrong = login(email, "WrongPassword1", 401);
        assertEquals("INVALID_CREDENTIALS", wrong.get("code").asText());
        JsonNode unknown = login(email(), PASSWORD, 401);
        assertEquals(wrong.get("message").asText(), unknown.get("message").asText(), "no account enumeration");

        long failures = count("SELECT count(*) FROM audit_logs WHERE action = ? AND actor_email = ?", AuditActions.LOGIN_FAILED, email);
        assertEquals(1L, failures, "failed login must be audited even though the request failed");
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_TOKEN"));

        Actor user = customer();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", user.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(user.id().toString()));
    }

    @Test
    void expiredAccessTokensAreRejected() throws Exception {
        Actor user = customer();
        JwtService past = new JwtService(TestProperties.defaults(),
                Clock.fixed(Instant.now().minus(Duration.ofHours(2)), ZoneOffset.UTC));
        String expired = past.generateAccessToken(AppUserPrincipal.from(user.user())).value();
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
    }

    @Test
    void refreshRotatesTokensAndDetectsReuse() throws Exception {
        String email = email();
        String original = register(email).get("refreshToken").asText();

        JsonNode rotated = read(mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + original + "\"}"))
                .andExpect(status().isOk()).andReturn());
        String next = rotated.get("refreshToken").asText();
        assertNotEquals(original, next);

        // replaying the old token is treated as theft: rejected, and the whole token family is revoked
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + original + "\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + next + "\"}"))
                .andExpect(status().isUnauthorized());
        assertEquals(1L, count("SELECT count(*) FROM audit_logs WHERE action = ? AND actor_email = ?", AuditActions.REFRESH_TOKEN_REUSE_DETECTED, email));
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        JsonNode session = register(email());
        String access = session.get("accessToken").asText();
        String refresh = session.get("refreshToken").asText();
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", "Bearer " + access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + refresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void suspendedAccountsLoseAccessImmediately() throws Exception {
        Actor admin = admin();
        Actor user = customer();
        perform(put("/api/v1/admin/users/" + user.id() + "/status"), admin,
                Map.of("status", UserStatus.SUSPENDED.name(), "reason", "test"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", user.bearer()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
        login(user.user().getEmail(), PASSWORD, 403);
    }
}
