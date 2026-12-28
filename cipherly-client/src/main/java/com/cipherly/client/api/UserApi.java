package com.cipherly.client.api;

import com.cipherly.common.user.UserSummary;
import java.util.List;
import java.util.Optional;
import tools.jackson.core.type.TypeReference;

public final class UserApi {

    private final HttpJsonClient http;

    public UserApi(HttpJsonClient http) {
        this.http = http;
    }

    public UserSummary me() {
        return http.get("/api/users/me", UserSummary.class);
    }

    public List<UserSummary> search(String query) {
        return http.get("/api/users/search?q=" + HttpJsonClient.encode(query), new TypeReference<>() { });
    }

    /** Finds the user whose username is exactly this one, ignoring case. */
    public Optional<UserSummary> findByUsername(String username) {
        return search(username).stream()
                .filter(user -> user.username().equalsIgnoreCase(username))
                .findFirst();
    }
}
