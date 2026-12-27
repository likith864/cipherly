package com.cipherly.client.realtime;

import java.time.Instant;

/** Where {@link ConnectionKeeper} gets access tokens. {@code HttpJsonClient} in the app, a fake in tests. */
public interface TokenSource {

    /**
     * Swaps the refresh token for a new pair now. Returns the new access token, or null if the
     * server refused (the session is over: log in again). Throws if the server can't be reached.
     */
    String renewAccessToken();

    /** When the current access token expires; null when logged out. */
    Instant accessTokenExpiresAt();
}
