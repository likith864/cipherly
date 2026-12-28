package com.cipherly.server.conversation;

import com.cipherly.server.error.NotFoundException;
import java.util.UUID;

public class ConversationNotFoundException extends NotFoundException {

    public ConversationNotFoundException(UUID conversationId) {
        super("Conversation not found: " + conversationId);
    }
}
