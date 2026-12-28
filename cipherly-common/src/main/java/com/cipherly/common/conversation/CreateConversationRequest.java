package com.cipherly.common.conversation;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateConversationRequest(@NotNull ConversationType type, @NotNull UUID participantId) {
}
