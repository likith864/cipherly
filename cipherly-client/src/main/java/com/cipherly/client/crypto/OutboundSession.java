package com.cipherly.client.crypto;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * This device's session for one chat: what it encrypts its own messages with. Immutable: every
 * change returns a new one, so a half-finished change can never be saved by mistake.
 *
 * @param index         the index the next message will use
 * @param chainKey      the ratchet's chain key at {@code index}; earlier ones are gone for good
 * @param sharedWith    members who have been sent this session's key
 * @param needsRotation someone left, so the next message must start a new session they never get
 */
public record OutboundSession(UUID conversationId, String sessionId, long index, byte[] chainKey,
                              String signingPrivateKey, String signingPublicKey, Set<UUID> sharedWith,
                              boolean needsRotation) {

    public OutboundSession {
        sharedWith = Set.copyOf(sharedWith);
    }

    /** The key at the current index: a member who gets it can read from the next message on, not before. */
    public SessionKey keyToShare() {
        return new SessionKey(conversationId, sessionId, index, chainKey, signingPublicKey);
    }

    public OutboundSession sharedAlsoWith(Collection<UUID> userIds) {
        Set<UUID> all = new HashSet<>(sharedWith);
        all.addAll(userIds);
        return new OutboundSession(conversationId, sessionId, index, chainKey, signingPrivateKey, signingPublicKey,
                all, needsRotation);
    }

    public OutboundSession markedForRotation() {
        return new OutboundSession(conversationId, sessionId, index, chainKey, signingPrivateKey, signingPublicKey,
                sharedWith, true);
    }

    OutboundSession advancedTo(byte[] nextChainKey) {
        return new OutboundSession(conversationId, sessionId, index + 1, nextChainKey, signingPrivateKey,
                signingPublicKey, sharedWith, needsRotation);
    }
}
