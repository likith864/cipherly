package com.cipherly.server.message.rule;

import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.server.conversation.Conversation;
import com.cipherly.server.conversation.ConversationMember;
import com.cipherly.server.conversation.NotConversationMemberException;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Everything a rule needs to decide whether a message may be sent. */
public record MessageContext(
        Conversation conversation,
        Optional<ConversationMember> membership,
        UUID senderId,
        SendMessageRequest request,
        Instant now) {

    /** The sender's membership; throws if the sender is not in the conversation. */
    public ConversationMember member() {
        return membership.orElseThrow(NotConversationMemberException::new);
    }
}
