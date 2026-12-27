package com.cipherly.common.conversation;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of the chat list.
 *
 * @param title the group name, or the other person's name for a direct chat
 */
public record ConversationSummary(UUID id, ConversationType type, String title, Instant lastActivityAt) {
}
