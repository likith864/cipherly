package com.cipherly.client.crypto;

import java.security.PublicKey;

/**
 * A private, signed channel from this device to one other device, used only to deliver session
 * keys (problem statement 9.2). An interface, so a stronger scheme such as full Olm could replace
 * the simplified one without changing its callers.
 */
public interface SecureChannelService {

    /** Encrypts {@code plaintext} so only the owner of {@code recipientIdentityKey} can read it, and signs it. */
    String seal(byte[] plaintext, PublicKey recipientIdentityKey);

    /**
     * Checks the signature against the sender's signing key, then decrypts with this device's identity key.
     *
     * @throws DecryptionException if it wasn't for this device, or wasn't signed by that sender
     */
    byte[] open(String sealed, PublicKey senderSigningKey);
}
