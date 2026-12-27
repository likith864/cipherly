package com.cipherly.client.realtime;

import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.realtime.RealtimeError;

/** What the console does when something arrives live. Called on the WebSocket's thread. */
public interface RealtimeListener {

    void onMessage(MessageResponse message);

    void onReceipt(ReceiptUpdate update);

    void onError(RealtimeError error);

    /** The link dropped without anyone asking; {@link ConnectionKeeper} is already retrying. */
    void onDisconnected();

    /** Back after a drop. Messages sent meanwhile were not pushed, so this is the moment to fetch them. */
    default void onReconnected() {
    }

    /** The refresh token was refused, so the client can't reconnect on its own: log in again. */
    default void onSessionEnded() {
    }
}
