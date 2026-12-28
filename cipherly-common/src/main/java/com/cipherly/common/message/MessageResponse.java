package com.cipherly.common.message;

import java.time.Instant;
import java.util.UUID;

/**
 * @param id               unique across all chats; what the API uses to point at a message
 * @param number           1, 2, 3... within this chat; what people see, such as "[#3]"
 * @param content          the text; null for ENCRYPTED messages until the client decrypts them
 * @param replyToMessageId the id of the message this replies to, or null
 * @param replyToNumber    that message's number in this chat, or null
 * @param ciphertext       ENCRYPTED only, like the three fields after it; see {@link SendMessageRequest}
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
        Instant createdAt,
        String ciphertext,
        String sessionId,
        Long messageIndex,
        String signature) {

    /** A plain message. */
    public MessageResponse(long id, long number, UUID conversationId, String clientMessageId, UUID senderId,
                           String senderUsername, MessageType type, String content, Long replyToMessageId,
                           Long replyToNumber, Instant createdAt) {
        this(id, number, conversationId, clientMessageId, senderId, senderUsername, type, content,
                replyToMessageId, replyToNumber, createdAt, null, null, null, null);
    }

    /** The same message with {@code text} to show, such as the decrypted text of an ENCRYPTED message. */
    public MessageResponse withContent(String text) {
        return new MessageResponse(id, number, conversationId, clientMessageId, senderId, senderUsername, type,
                text, replyToMessageId, replyToNumber, createdAt, ciphertext, sessionId, messageIndex, signature);
    }
}
