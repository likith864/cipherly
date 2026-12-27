package com.cipherly.server.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings under {@code cipherly.jwt} in application.yml.
 *
 * @param secret          base64 text of at least 32 random bytes, used to sign tokens
 * @param accessTokenTtl  how long an access token stays valid
 * @param refreshTokenTtl how long a refresh token stays valid if it isn't used
 */
@ConfigurationProperties("cipherly.jwt")
public record JwtProperties(String secret, Duration accessTokenTtl, Duration refreshTokenTtl) {
}
