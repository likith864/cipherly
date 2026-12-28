package com.cipherly.common.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * A TEXT message carries {@code content}. An ENCRYPTED one, for secure chats, carries the other
 * four fields instead, and the server can't read any of them. Which fields a type needs is checked
 * by ClientMessageTypeRule on the server.
 *
 * @param clientMessageId  a unique id the client makes up (a UUID); resending it never creates a duplicate
 * @param replyToMessageId the message being replied to, or null
 * @param ciphertext       the encrypted text, Base64
 * @param sessionId        the sender's encryption session, so members know which key to use
 * @param messageIndex     the message's place in that session's ratchet
 * @param signature        the sender's session signature, Base64, so nobody can forge their messages
 */
public record SendMessageRequest(
        @NotBlank @Size(max = 64) String clientMessageId,
        @NotNull MessageType type,
        @Size(max = 4000) String content,
        Long replyToMessageId,
        @Size(max = 8000) String ciphertext,
        @Size(max = 64) String sessionId,
        @PositiveOrZero Long messageIndex,
        @Size(max = 200) String signature) {

    /** A plain message. */
    public SendMessageRequest(String clientMessageId, MessageType type, String content, Long replyToMessageId) {
        this(clientMessageId, type, content, replyToMessageId, null, null, null, null);
    }

    public static SendMessageRequest encrypted(String clientMessageId, Long replyToMessageId, String ciphertext,
                                               String sessionId, long messageIndex, String signature) {
        return new SendMessageRequest(clientMessageId, MessageType.ENCRYPTED, null, replyToMessageId,
                ciphertext, sessionId, messageIndex, signature);
    }
}
