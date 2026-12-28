package com.cipherly.client.crypto;

/** One encrypted message, as it travels: everything a member needs, none of it readable without the key. */
public record EncryptedMessage(String sessionId, long index, String ciphertext, String signature) {
}
