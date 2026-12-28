package com.cipherly.client.secure;

import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.common.todevice.SendToDeviceRequest;
import java.util.Optional;
import java.util.UUID;

/** What {@link SessionManager} needs from the server; an interface so tests can use a fake. */
public interface KeyServer {

    /** Empty if that user hasn't set up encryption yet. */
    Optional<UserKeysResponse> keysOf(UUID userId);

    void sendKeyShares(SendToDeviceRequest request);
}
