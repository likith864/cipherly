package com.cipherly.client.crypto;

/** @param next the session after this message, its ratchet moved on one step; save it before sending */
public record EncryptionResult(EncryptedMessage message, OutboundSession next) {
}
