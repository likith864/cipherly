package com.cipherly.server.conversation;

import com.cipherly.common.PageResponse;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.CreateConversationRequest;
import com.cipherly.common.conversation.MemberRole;
import com.cipherly.server.error.BusinessRuleException;
import com.cipherly.server.user.UserService;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository memberRepository;
    private final ConversationAccess access;
    private final ConversationMapper mapper;
    private final UserService userService;
    private final Clock clock;

    public ConversationService(ConversationRepository conversationRepository,
                               ConversationMemberRepository memberRepository, ConversationAccess access,
                               ConversationMapper mapper, UserService userService, Clock clock) {
        this.conversationRepository = conversationRepository;
        this.memberRepository = memberRepository;
        this.access = access;
        this.mapper = mapper;
        this.userService = userService;
        this.clock = clock;
    }

    /** Starts a direct chat (plain or secure), or returns the existing one of that kind between the same two people. */
    @Transactional
    public DirectChatResult startDirectChat(CreateConversationRequest request, UUID requesterId) {
        ConversationType type = request.type();
        if (type != ConversationType.DIRECT && type != ConversationType.SECURE_DIRECT) {
            throw new BusinessRuleException(
                    "Only DIRECT or SECURE_DIRECT chats can be started here; create groups with /api/groups");
        }
        UUID participantId = request.participantId();
        if (participantId.equals(requesterId)) {
            throw new BusinessRuleException("You cannot start a chat with yourself");
        }
        userService.findUser(participantId);

        Optional<Conversation> existing = conversationRepository.findByDirectKey(
                Conversation.directKeyOf(type, requesterId, participantId));
        if (existing.isPresent()) {
            return new DirectChatResult(mapper.toDetails(existing.get(), requesterId), false);
        }

        Instant now = clock.instant();
        Conversation conversation = conversationRepository.save(Conversation.direct(type, requesterId, participantId, now));
        memberRepository.save(new ConversationMember(conversation.getId(), requesterId, MemberRole.MEMBER, now));
        memberRepository.save(new ConversationMember(conversation.getId(), participantId, MemberRole.MEMBER, now));
        return new DirectChatResult(mapper.toDetails(conversation, requesterId), true);
    }

    @Transactional(readOnly = true)
    public PageResponse<ConversationSummary> listConversations(UUID userId, int page, int size) {
        Page<Conversation> conversations = conversationRepository.findAllForMember(userId, PageRequest.of(page, size));
        return new PageResponse<>(
                conversations.getContent().stream().map(c -> mapper.toSummary(c, userId)).toList(),
                conversations.getNumber(), conversations.getSize(),
                conversations.getTotalElements(), conversations.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ConversationDetails getConversation(UUID conversationId, UUID userId) {
        return mapper.toDetails(access.requireMember(conversationId, userId), userId);
    }

    /** @param created false when an existing chat was returned instead */
    public record DirectChatResult(ConversationDetails conversation, boolean created) {
    }
}
