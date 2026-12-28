package com.cipherly.common.message;

import java.time.Instant;
import java.util.UUID;

/**
 * Pushed live to a message's sender when a recipient's status changes.
 *
 * @param messageNumber the message's number in its chat, as people see it
 */
public record ReceiptUpdate(long messageId, long messageNumber, UUID conversationId, UUID userId,
                            DeliveryStatus status, Instant updatedAt) {
}
