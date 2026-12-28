package com.cipherly.common.todevice;

import java.time.Instant;
import java.util.UUID;

/** A key share waiting for this device: pushed live, or fetched after being offline. */
public record ToDeviceMessage(long id, UUID senderId, UUID conversationId, String ciphertext, Instant createdAt) {
}
