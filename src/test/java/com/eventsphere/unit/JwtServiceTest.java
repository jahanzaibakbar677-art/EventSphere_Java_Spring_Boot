package com.eventsphere.unit;

import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.security.JwtService;
import com.eventsphere.support.TestProperties;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");
    private final AppUserPrincipal user = new AppUserPrincipal(UUID.randomUUID(), "user@test.dev", "Test User", "x",
            Set.of(RoleName.CUSTOMER), true);

    private JwtService serviceAt(Instant instant) {
        return new JwtService(TestProperties.defaults(), Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("issued token validates and carries the user id; expiry = now + TTL")
    void roundTrip() {
        JwtService service = serviceAt(NOW);
        JwtService.IssuedToken token = service.generateAccessToken(user);
        assertEquals(user.getId(), service.validateAndGetUserId(token.value()));
        assertEquals(NOW.plus(Duration.ofMinutes(15)), token.expiresAt());
    }

    @Test
    @DisplayName("expired tokens are rejected")
    void expiredTokenRejected() {
        String token = serviceAt(NOW).generateAccessToken(user).value();
        JwtService later = serviceAt(NOW.plus(Duration.ofMinutes(16)));
        assertThrows(ExpiredJwtException.class, () -> later.validateAndGetUserId(token));
    }

    @Test
    @DisplayName("tampered tokens are rejected")
    void tamperedTokenRejected() {
        JwtService service = serviceAt(NOW);
        String token = service.generateAccessToken(user).value();
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + "x." + parts[2];
        assertThrows(JwtException.class, () -> service.validateAndGetUserId(tampered));
    }

    @Test
    @DisplayName("tokens signed with another key are rejected")
    void foreignKeyRejected() {
        String token = serviceAt(NOW).generateAccessToken(user).value();
        JwtService other = new JwtService(TestProperties.withSecrets(TestProperties.TICKET_SECRET, TestProperties.TICKET_SECRET),
                Clock.fixed(NOW, ZoneOffset.UTC));
        assertThrows(JwtException.class, () -> other.validateAndGetUserId(token));
    }

    @Test
    @DisplayName("startup fails fast without a strong secret")
    void weakSecretRejected() {
        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> new JwtService(TestProperties.withSecrets("", TestProperties.TICKET_SECRET), Clock.systemUTC()));
        assertTrue(missing.getMessage().contains("must be configured"));
        assertThrows(IllegalStateException.class,
                () -> new JwtService(TestProperties.withSecrets("c2hvcnQ=", TestProperties.TICKET_SECRET), Clock.systemUTC()));
    }
}
