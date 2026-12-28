package com.cipherly.client.realtime;

import com.cipherly.common.conversation.MembershipEvent;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.common.todevice.ToDeviceMessage;

/**
 * What the console does when something arrives live. Called on the WebSocket's thread.
 * Every kind of frame from the server is an abstract method, so a listener (or a wrapper such as
 * ConnectionKeeper's) that forgets one doesn't compile, instead of dropping it in silence.
 */
public interface RealtimeListener {

    void onMessage(MessageResponse message);

    void onReceipt(ReceiptUpdate update);

    void onError(RealtimeError error);

    /** A key share for a secure chat, sealed for this device. */
    void onKeyShare(ToDeviceMessage share);

    /** People joined or left a group this user is in (or this user left). */
    void onMembershipChanged(MembershipEvent event);

    /** The link dropped without anyone asking; {@link ConnectionKeeper} is already retrying. */
    void onDisconnected();

    /** Back after a drop. Messages sent meanwhile were not pushed, so this is the moment to fetch them. */
    default void onReconnected() {
    }

    /** The refresh token was refused, so the client can't reconnect on its own: log in again. */
    default void onSessionEnded() {
    }
}
