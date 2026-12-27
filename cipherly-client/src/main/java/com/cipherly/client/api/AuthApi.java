package com.cipherly.client.api;

import com.cipherly.common.auth.LoginRequest;
import com.cipherly.common.auth.LoginResponse;
import com.cipherly.common.auth.RefreshTokenRequest;
import com.cipherly.common.auth.RegisterRequest;
import com.cipherly.common.auth.RegisterResponse;
import com.cipherly.common.status.ServerStatusResponse;

public final class AuthApi {

    private final HttpJsonClient http;

    public AuthApi(HttpJsonClient http) {
        this.http = http;
    }

    public ServerStatusResponse status() {
        return http.get("/api/status", ServerStatusResponse.class);
    }

    public RegisterResponse register(RegisterRequest request) {
        return http.post("/api/auth/register", request, RegisterResponse.class);
    }

    public LoginResponse login(LoginRequest request) {
        return http.post("/api/auth/login", request, LoginResponse.class);
    }

    /** Revokes the refresh token on the server, so a copy of it is useless. */
    public void logout(String refreshToken) {
        http.post("/api/auth/logout", new RefreshTokenRequest(refreshToken));
    }
}
