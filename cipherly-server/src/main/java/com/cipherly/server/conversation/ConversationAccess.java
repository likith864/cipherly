package com.cipherly.server.conversation;

import java.util.UUID;
import org.springframework.stereotype.Component;

/** Answers "can this user see this conversation?" for every feature that needs to ask. */
@Component
public class ConversationAccess {

    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository memberRepository;

    public ConversationAccess(ConversationRepository conversationRepository,
                              ConversationMemberRepository memberRepository) {
        this.conversationRepository = conversationRepository;
        this.memberRepository = memberRepository;
    }

    public Conversation findConversation(UUID conversationId) {
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));
    }

    /** Like findConversation, but holds the row locked until the transaction ends. */
    public Conversation lockConversation(UUID conversationId) {
        return conversationRepository.findByIdForUpdate(conversationId)
                .orElseThrow(() -> new ConversationNotFoundException(conversationId));
    }

    /** Returns the conversation if the user is in it; otherwise throws. */
    public Conversation requireMember(UUID conversationId, UUID userId) {
        Conversation conversation = findConversation(conversationId);
        if (!memberRepository.existsByConversationIdAndUserId(conversationId, userId)) {
            throw new NotConversationMemberException();
        }
        return conversation;
    }

    public ConversationMember findMembership(UUID conversationId, UUID userId) {
        return memberRepository.findByConversationIdAndUserId(conversationId, userId)
                .orElseThrow(NotConversationMemberException::new);
    }
}
