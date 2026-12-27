package com.cipherly.common.message;

import java.time.Instant;
import java.util.UUID;

/** One recipient's status for one message, as shown in the "read by" list. */
public record ReceiptResponse(UUID userId, String username, DeliveryStatus status, Instant updatedAt) {
}
