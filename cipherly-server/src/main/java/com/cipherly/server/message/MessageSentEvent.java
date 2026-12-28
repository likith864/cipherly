package com.cipherly.server.message;

import com.cipherly.common.message.MessageResponse;
import java.util.List;
import java.util.UUID;

/**
 * Published after a new message is saved. Messaging does not know who listens: the real-time
 * gateway uses it to push the message to everyone online.
 */
public record MessageSentEvent(MessageResponse message, List<UUID> recipientIds) {
}
