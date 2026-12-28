package com.cipherly.client.api;

import com.cipherly.common.auth.LoginResponse;
import com.cipherly.client.realtime.TokenSource;
import com.cipherly.common.auth.RefreshTokenRequest;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The only class in the client that knows about HTTP and JSON. Everything else calls typed
 * methods such as {@code get("/api/users/me", UserSummary.class)}.
 */
public final class HttpJsonClient implements TokenSource {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String AUTH_PATH = "/api/auth/";
    private static final String REFRESH_PATH = AUTH_PATH + "refresh";

    private final URI baseUrl;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile Instant accessTokenExpiresAt;

    public HttpJsonClient(URI baseUrl) {
        this.baseUrl = baseUrl;
    }

    public URI baseUrl() {
        return baseUrl;
    }

    public JsonMapper jsonMapper() {
        return jsonMapper;
    }

    public synchronized void useTokens(LoginResponse tokens) {
        this.accessToken = tokens.accessToken();
        this.refreshToken = tokens.refreshToken();
        this.accessTokenExpiresAt = Instant.now().plusSeconds(tokens.expiresInSeconds());
    }

    public synchronized void clearTokens() {
        this.accessToken = null;
        this.refreshToken = null;
        this.accessTokenExpiresAt = null;
    }

    @Override
    public Instant accessTokenExpiresAt() {
        return accessTokenExpiresAt;
    }

    /** Renews now, before the access token expires (the live connection needs a fresh one). */
    @Override
    public synchronized String renewAccessToken() {
        String current = accessToken;
        if (current == null) {
            return null;
        }
        return renewTokens(current) ? accessToken : null;
    }

    /** Needed at logout, to tell the server to revoke it. */
    public String refreshToken() {
        return refreshToken;
    }

    public <T> T get(String path, Class<T> responseType) {
        return jsonMapper.readValue(exchange("GET", path, null), responseType);
    }

    public <T> T get(String path, TypeReference<T> responseType) {
        return jsonMapper.readValue(exchange("GET", path, null), responseType);
    }

    public <T> T post(String path, Object body, Class<T> responseType) {
        return jsonMapper.readValue(exchange("POST", path, body), responseType);
    }

    public void post(String path, Object body) {
        exchange("POST", path, body);
    }

    public <T> T put(String path, Object body, Class<T> responseType) {
        return jsonMapper.readValue(exchange("PUT", path, body), responseType);
    }

    public <T> T patch(String path, Object body, Class<T> responseType) {
        return jsonMapper.readValue(exchange("PATCH", path, body), responseType);
    }

    public void delete(String path) {
        exchange("DELETE", path, null);
    }

    public static String encode(String queryValue) {
        return URLEncoder.encode(queryValue, StandardCharsets.UTF_8);
    }

    /**
     * Sends the request. A 401 while logged in usually means the access token expired: get a new
     * pair with the refresh token, then try once more. The user never notices.
     */
    private String exchange(String method, String path, Object body) {
        String tokenUsed = accessToken;
        HttpResponse<String> response = send(request(method, path, body, tokenUsed));
        if (response.statusCode() == 401 && tokenUsed != null && !path.startsWith(AUTH_PATH)
                && renewTokens(tokenUsed)) {
            response = send(request(method, path, body, accessToken));
        }
        if (response.statusCode() >= 400) {
            throw new ApiException(response.statusCode(), errorMessageOf(response));
        }
        return response.body().isEmpty() ? "null" : response.body();
    }

    private HttpRequest request(String method, String path, Object body, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(baseUrl.resolve(path))
                .timeout(TIMEOUT)
                .header("Accept", "application/json")
                .method(method, body == null
                        ? BodyPublishers.noBody()
                        : BodyPublishers.ofString(jsonMapper.writeValueAsString(body)));
        if (body != null) {
            request.header("Content-Type", "application/json");
        }
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return request.build();
    }

    /**
     * Swaps the refresh token for a new pair. Synchronized, and checks which token failed: if the
     * WebSocket thread and the main thread both hit the expired token, only one refreshes. The
     * other sees the token already changed and just retries. (Two refreshes with the same token
     * would look like a stolen token to the server, which would log the user out.)
     *
     * @return true if there is a fresh access token to retry with
     */
    private synchronized boolean renewTokens(String expiredAccessToken) {
        if (!expiredAccessToken.equals(accessToken)) {
            return accessToken != null;
        }
        if (refreshToken == null) {
            return false;
        }
        HttpResponse<String> response = send(request("POST", REFRESH_PATH, new RefreshTokenRequest(refreshToken), null));
        if (response.statusCode() != 200) {
            clearTokens();
            return false;
        }
        useTokens(jsonMapper.readValue(response.body(), LoginResponse.class));
        return true;
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new ApiException(0, "Cannot reach the server at " + baseUrl + ". Is it running?");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(0, "Interrupted");
        }
    }

    /** Reads the server's problem-details JSON: "detail", plus any field errors. */
    private String errorMessageOf(HttpResponse<String> response) {
        if (response.statusCode() == 401 && response.body().isBlank()) {
            return "Your session has expired. Use /login";
        }
        try {
            JsonNode problem = jsonMapper.readTree(response.body());
            StringBuilder message = new StringBuilder(problem.path("detail").asString("Request failed"));
            JsonNode errors = problem.path("errors");
            if (errors.isObject()) {
                Map<String, String> fieldErrors = jsonMapper.convertValue(errors, new TypeReference<>() { });
                fieldErrors.forEach((field, error) -> message.append("\n  ").append(field).append(": ").append(error));
            }
            return message.toString();
        } catch (RuntimeException e) {
            return "Request failed with status " + response.statusCode();
        }
    }
}
