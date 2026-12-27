package com.cipherly.server.realtime;

import java.security.Principal;
import java.util.UUID;

/**
 * The user behind a WebSocket connection. Spring Security sets the principal from the JWT during
 * the handshake, and its name is the token's subject: the user id. That is also the name
 * {@code convertAndSendToUser(name, ...)} matches against.
 */
final class Principals {

    private Principals() {
    }

    static UUID userIdOf(Principal principal) {
        return UUID.fromString(principal.getName());
    }
}
