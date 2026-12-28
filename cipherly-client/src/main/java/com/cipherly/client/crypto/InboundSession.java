package com.cipherly.client.crypto;

import java.util.UUID;

/**
 * Another sender's session (or a copy of our own), as received in a key share: it can decrypt
 * that sender's messages from {@code firstIndex} on.
 *
 * @param chainKey the ratchet's chain key at {@code firstIndex}
 */
public record InboundSession(UUID senderId, UUID conversationId, String sessionId, long firstIndex, byte[] chainKey,
                             String signingKey) {

    public static InboundSession of(UUID senderId, SessionKey key) {
        return new InboundSession(senderId, key.conversationId(), key.sessionId(), key.index(), key.chainKey(),
                key.signingKey());
    }
}
