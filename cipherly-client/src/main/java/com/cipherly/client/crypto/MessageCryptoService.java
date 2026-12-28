package com.cipherly.client.crypto;

import java.util.UUID;

/**
 * Encrypts chat messages once for everyone, with a session whose key is shared separately
 * (problem statement 9.3). An interface, so a stronger implementation could replace it later.
 */
public interface MessageCryptoService {

    OutboundSession newSession(UUID conversationId);

    EncryptionResult encrypt(OutboundSession session, String plaintext);

    /** @throws DecryptionException if it can't be decrypted with this session, or doesn't check out */
    String decrypt(InboundSession session, EncryptedMessage message);
}
