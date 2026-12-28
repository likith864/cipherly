package com.cipherly.common.auth;

/**
 * What login and refresh return.
 *
 * @param accessToken      a JWT sent with every request; short-lived
 * @param expiresInSeconds how long the access token is valid
 * @param refreshToken     sent only to /api/auth/refresh to get a new pair; long-lived and single-use
 */
public record LoginResponse(String accessToken, long expiresInSeconds, String refreshToken) {
}
