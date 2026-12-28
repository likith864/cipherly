package com.cipherly.client.api;

import com.cipherly.common.keys.PublishKeysRequest;
import com.cipherly.common.keys.UserKeysResponse;
import java.util.Optional;
import java.util.UUID;

/** The server's key directory: public keys only. */
public final class KeysApi {

    private static final int NOT_FOUND = 404;

    private final HttpJsonClient http;

    public KeysApi(HttpJsonClient http) {
        this.http = http;
    }

    public UserKeysResponse publish(PublishKeysRequest keys) {
        return http.put("/api/keys/me", keys, UserKeysResponse.class);
    }

    /** Empty if that user hasn't set up encryption yet (they haven't logged in with this client). */
    public Optional<UserKeysResponse> keysOf(UUID userId) {
        try {
            return Optional.of(http.get("/api/keys/" + userId, UserKeysResponse.class));
        } catch (ApiException e) {
            if (e.status() == NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
