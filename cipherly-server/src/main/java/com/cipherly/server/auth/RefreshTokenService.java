package com.cipherly.server.auth;

import com.cipherly.server.security.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Issues and redeems refresh tokens. Each one works once: redeeming it revokes it, and the caller
 * issues a fresh one (rotation). Redeeming a token that was already used means a copy of it is
 * in someone else's hands, so every token of that user is revoked (reuse detection).
 *
 * <p>Runs inside the caller's transaction (see {@link AuthService}).
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, JwtProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    /** Returns the token to hand to the client. Only its hash is saved. */
    public String issue(UUID userId) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        Instant now = clock.instant();
        repository.save(new RefreshToken(userId, hash(token), now, now.plus(properties.refreshTokenTtl())));
        return token;
    }

    /** Uses the token up and returns whose it was. */
    public UUID redeem(String token) {
        RefreshToken stored = repository.findByTokenHash(hash(token)).orElseThrow(InvalidRefreshTokenException::new);
        Instant now = clock.instant();
        if (stored.isRevoked()) {
            int revoked = repository.revokeAllForUser(stored.getUserId(), now);
            log.warn("A used refresh token was presented again for user {}; revoked {} live tokens",
                    stored.getUserId(), revoked);
            throw new InvalidRefreshTokenException();
        }
        if (stored.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }
        stored.revoke(now);
        return stored.getUserId();
    }

    /** Logout. An unknown or already revoked token is fine: the result is the same. */
    public void revoke(String token) {
        repository.findByTokenHash(hash(token)).ifPresent(stored -> stored.revoke(clock.instant()));
    }

    /**
     * SHA-256 is enough here, unlike passwords: the token is 32 random bytes, so there is nothing
     * to guess, and a slow hash like BCrypt would only slow down every refresh.
     */
    private static String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java runtime has SHA-256", e);
        }
    }
}
