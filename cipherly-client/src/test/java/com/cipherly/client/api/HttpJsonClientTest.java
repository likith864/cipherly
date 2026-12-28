package com.cipherly.client.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.common.auth.LoginResponse;
import com.cipherly.common.auth.RegisterRequest;
import com.cipherly.common.auth.RegisterResponse;
import com.cipherly.common.user.UserSummary;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * Talks to a fake server (the JDK's built-in HttpServer) that answers the way Cipherly's server
 * does, so the client's HTTP handling is tested without starting the real server.
 */
class HttpJsonClientTest {

    private static final RegisterRequest REGISTRATION =
            new RegisterRequest("Likith", "likith", "likith@test.com", "Password123");
    private static final String ME_JSON = """
            {"id": "2f51a7ec-3e23-468e-a3c0-17059745e1eb", "name": "Likith", "username": "likith"}""";

    private HttpServer fakeServer;

    @AfterEach
    void stopFakeServer() {
        fakeServer.stop(0);
    }

    @Test
    void anEmailAlreadyRegisteredBecomesAnApiExceptionWithTheServersMessage() throws IOException {
        AuthApi authApi = new AuthApi(clientFor(Map.of("/", answer(409, """
                {"title": "Conflict", "status": 409, "detail": "An account with this email already exists"}"""))));

        assertThatThrownBy(() -> authApi.register(REGISTRATION))
                .isInstanceOf(ApiException.class)
                .hasMessage("An account with this email already exists");
    }

    @Test
    void fieldErrorsAreListedUnderTheDetail() throws IOException {
        AuthApi authApi = new AuthApi(clientFor(Map.of("/", answer(400, """
                {"status": 400, "detail": "Validation failed", "errors": {"email": "must be a well-formed email address"}}"""))));

        assertThatThrownBy(() -> authApi.register(REGISTRATION))
                .isInstanceOf(ApiException.class)
                .hasMessage("Validation failed\n  email: must be a well-formed email address");
    }

    @Test
    void aSuccessfulRegistrationReturnsTheServersMessage() throws IOException {
        AuthApi authApi = new AuthApi(clientFor(Map.of("/", answer(201, """
                {"message": "User registered successfully"}"""))));

        RegisterResponse response = authApi.register(REGISTRATION);

        assertThat(response.message()).isEqualTo("User registered successfully");
    }

    @Test
    void anExpiredAccessTokenIsRenewedOnceAndTheRequestRetried() throws IOException {
        AtomicInteger refreshCalls = new AtomicInteger();
        HttpJsonClient http = clientFor(Map.of(
                "/api/users/me", exchange -> {
                    boolean renewed = "Bearer new-access".equals(exchange.getRequestHeaders().getFirst("Authorization"));
                    respond(exchange, renewed ? 200 : 401, renewed ? ME_JSON : "");
                },
                "/api/auth/refresh", exchange -> {
                    refreshCalls.incrementAndGet();
                    respond(exchange, 200, """
                            {"accessToken": "new-access", "expiresInSeconds": 3600, "refreshToken": "new-refresh"}""");
                }));
        http.useTokens(new LoginResponse("expired-access", 3600, "old-refresh"));

        UserSummary me = http.get("/api/users/me", UserSummary.class);

        assertThat(me.username()).isEqualTo("likith");
        assertThat(refreshCalls).hasValue(1);
        assertThat(http.refreshToken()).isEqualTo("new-refresh");
    }

    @Test
    void whenTheRefreshTokenIsRefusedTooTheUserIsAskedToLogInAgain() throws IOException {
        HttpJsonClient http = clientFor(Map.of(
                "/api/users/me", answer(401, ""),
                "/api/auth/refresh", answer(401, """
                        {"status": 401, "detail": "Your session has expired. Log in again"}""")));
        http.useTokens(new LoginResponse("expired-access", 3600, "revoked-refresh"));

        assertThatThrownBy(() -> http.get("/api/users/me", UserSummary.class))
                .isInstanceOf(ApiException.class)
                .hasMessage("Your session has expired. Use /login");
        assertThat(http.refreshToken()).isNull();
    }

    /** Starts a fake server on a free local port, with one handler per path. */
    private HttpJsonClient clientFor(Map<String, HttpHandler> handlers) throws IOException {
        fakeServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        handlers.forEach(fakeServer::createContext);
        fakeServer.start();
        return new HttpJsonClient(URI.create("http://127.0.0.1:" + fakeServer.getAddress().getPort()));
    }

    private static HttpHandler answer(int status, String body) {
        return exchange -> respond(exchange, status, body);
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
        exchange.close();
    }
}
