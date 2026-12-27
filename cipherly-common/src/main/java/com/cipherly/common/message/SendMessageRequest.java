package com.cipherly.common.message;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * @param clientMessageId a unique id the client makes up (a UUID); resending it never creates a duplicate
 * @param replyToMessageId the message being replied to, or null
 */
public record SendMessageRequest(
        @NotBlank @Size(max = 64) String clientMessageId,
        @NotNull MessageType type,
        @NotBlank @Size(max = 4000) String content,
        Long replyToMessageId) {
}
