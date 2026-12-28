package com.cipherly.client.crypto;

import java.util.UUID;

/**
 * What a member needs to read one sender's messages from {@code index} on. Sent to each member
 * over the secure channel, never in the clear.
 *
 * @param chainKey   the ratchet's chain key at {@code index}
 * @param signingKey the session's Ed25519 public key, Base64, to check each message's signature
 */
public record SessionKey(UUID conversationId, String sessionId, long index, byte[] chainKey, String signingKey) {
}
