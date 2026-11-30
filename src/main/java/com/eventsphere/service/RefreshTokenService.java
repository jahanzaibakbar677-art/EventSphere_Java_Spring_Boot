package com.eventsphere.service;

import com.eventsphere.config.AppProperties;
import com.eventsphere.entity.RefreshToken;
import com.eventsphere.entity.User;
import com.eventsphere.exception.ApiException;
import com.eventsphere.exception.ForbiddenException;
import com.eventsphere.exception.UnauthorizedException;
import com.eventsphere.repository.RefreshTokenRepository;
import com.eventsphere.security.TokenHasher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Opaque, rotating refresh tokens. Every refresh revokes the presented token and issues a new one.
 * Presenting an already-revoked token is treated as theft: all of the user's tokens are revoked.
 */
@Service
public class RefreshTokenService {

    private final RefreshTokenRepository repository;
    private final AuditService auditService;
    private final Duration ttl;
    private final Clock clock;

    public RefreshTokenService(RefreshTokenRepository repository, AuditService auditService,
                               AppProperties properties, Clock clock) {
        this.repository = repository;
        this.auditService = auditService;
        this.ttl = properties.security().jwt().refreshTokenTtl();
        this.clock = clock;
    }

    @Transactional
    public IssuedRefreshToken issue(User user) {
        String raw = TokenHasher.newOpaqueToken();
        Instant expiresAt = clock.instant().plus(ttl);
        RefreshToken token = repository.save(new RefreshToken(user, TokenHasher.sha256(raw), expiresAt));
        return new IssuedRefreshToken(token.getId(), raw, expiresAt, user);
    }

    /** Commits even when rejecting a reused token so that the family revocation is persisted. */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedRefreshToken rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshToken current = repository.lockByTokenHash(TokenHasher.sha256(rawToken))
                .orElseThrow(() -> new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is invalid."));
        User user = current.getUser();
        if (current.getRevokedAt() != null) {
            repository.revokeAllForUser(user.getId(), now);
            auditService.recordAs(user.getId(), user.getEmail(), AuditActions.REFRESH_TOKEN_REUSE_DETECTED,
                    "User", user.getId(), "tokenId", current.getId());
            throw new UnauthorizedException("INVALID_REFRESH_TOKEN", "Refresh token is invalid.");
        }
        if (!current.getExpiresAt().isAfter(now)) {
            throw new UnauthorizedException("REFRESH_TOKEN_EXPIRED", "Refresh token has expired.");
        }
        if (!user.isActive()) {
            throw new ForbiddenException("This account is not active.");
        }
        IssuedRefreshToken next = issue(user);
        current.revoke(now, next.id());
        return next;
    }

    /** Revokes a token if it belongs to the given user. Unknown tokens are ignored (idempotent logout). */
    @Transactional
    public boolean revoke(String rawToken, UUID userId) {
        return repository.lockByTokenHash(TokenHasher.sha256(rawToken))
                .filter(t -> t.getUser().getId().equals(userId) && t.getRevokedAt() == null)
                .map(t -> {
                    t.revoke(clock.instant(), null);
                    return true;
                })
                .orElse(false);
    }

    @Transactional
    public void revokeAll(UUID userId) {
        repository.revokeAllForUser(userId, clock.instant());
    }

    public record IssuedRefreshToken(UUID id, String rawToken, Instant expiresAt, User user) {
    }
}
