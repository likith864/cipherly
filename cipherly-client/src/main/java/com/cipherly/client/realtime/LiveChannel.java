package com.cipherly.client.realtime;

/** A live link that can be opened with a token and closed. {@link RealtimeConnection} in the app, a fake in tests. */
public interface LiveChannel {

    /** Opens the link; throws if the server refuses or can't be reached. */
    void connect(String accessToken, RealtimeListener listener);

    /** Closes it on purpose: the listener is not told it dropped. */
    void disconnect();
}
