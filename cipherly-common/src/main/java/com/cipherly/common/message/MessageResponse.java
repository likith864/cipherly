package com.cipherly.common.message;

import java.time.Instant;
import java.util.UUID;

/**
 * @param id               unique across all chats; what the API uses to point at a message
 * @param number           1, 2, 3... within this chat; what people see, such as "[#3]"
 * @param replyToMessageId the id of the message this replies to, or null
 * @param replyToNumber    that message's number in this chat, or null
 */
public record MessageResponse(
        long id,
        long number,
        UUID conversationId,
        String clientMessageId,
        UUID senderId,
        String senderUsername,
        MessageType type,
        String content,
        Long replyToMessageId,
        Long replyToNumber,
        Instant createdAt) {
}
