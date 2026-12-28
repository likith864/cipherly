package com.cipherly.common.auth;

import jakarta.validation.constraints.NotBlank;

/** The body of /api/auth/refresh and /api/auth/logout. */
public record RefreshTokenRequest(@NotBlank String refreshToken) {
}
