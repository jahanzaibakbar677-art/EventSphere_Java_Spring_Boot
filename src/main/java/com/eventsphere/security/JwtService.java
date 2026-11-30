package com.eventsphere.security;

import com.eventsphere.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/** Issues and validates short-lived HS256 access tokens. */
@Service
public class JwtService {

    private final SecretKey key;
    private final Duration accessTokenTtl;
    private final String issuer;
    private final Clock clock;

    public JwtService(AppProperties properties, Clock clock) {
        AppProperties.Jwt jwt = properties.security().jwt();
        this.key = Keys.hmacShaKeyFor(SecretKeys.decode(jwt.secret(), "eventsphere.security.jwt.secret (JWT_SECRET)"));
        this.accessTokenTtl = jwt.accessTokenTtl();
        this.issuer = jwt.issuer();
        this.clock = clock;
    }

    public IssuedToken generateAccessToken(AppUserPrincipal user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(accessTokenTtl);
        String token = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(user.getId().toString())
                .claim("email", user.getUsername())
                .claim("roles", user.getRoles().stream().map(Enum::name).sorted().toList())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /**
     * Validates signature, issuer and expiry, returning the user id (subject).
     *
     * @throws JwtException if the token is invalid or expired
     */
    public UUID validateAndGetUserId(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(issuer)
                .clock(() -> Date.from(clock.instant()))
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return UUID.fromString(claims.getSubject());
    }

    public record IssuedToken(String value, Instant expiresAt) {
    }

    /** Shared helper for decoding Base64 secrets with a clear startup error. */
    static final class SecretKeys {
        private SecretKeys() {
        }

        static byte[] decode(String base64, String propertyName) {
            if (base64 == null || base64.isBlank()) {
                throw new IllegalStateException(propertyName + " must be configured");
            }
            byte[] bytes;
            try {
                bytes = Decoders.BASE64.decode(base64.trim());
            } catch (RuntimeException e) {
                throw new IllegalStateException(propertyName + " must be Base64 encoded", e);
            }
            if (bytes.length < 32) {
                throw new IllegalStateException(propertyName + " must decode to at least 256 bits");
            }
            return bytes;
        }
    }
}
