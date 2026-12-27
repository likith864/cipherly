package com.cipherly.server.conversation;

import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.server.user.User;
import com.cipherly.server.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Turns conversation entities into the DTOs the API returns. */
@Component
public class ConversationMapper {

    private final ConversationMemberRepository memberRepository;
    private final UserRepository userRepository;

    public ConversationMapper(ConversationMemberRepository memberRepository, UserRepository userRepository) {
        this.memberRepository = memberRepository;
        this.userRepository = userRepository;
    }

    public ConversationSummary toSummary(Conversation conversation, UUID viewerId) {
        List<ConversationMember> members = memberRepository.findByConversationIdOrderByJoinedAt(conversation.getId());
        return new ConversationSummary(conversation.getId(), conversation.getType(),
                titleFor(conversation, members, usersOf(members), viewerId), conversation.getLastActivityAt());
    }

    public ConversationDetails toDetails(Conversation conversation, UUID viewerId) {
        List<ConversationMember> members = memberRepository.findByConversationIdOrderByJoinedAt(conversation.getId());
        Map<UUID, User> users = usersOf(members);
        List<MemberDetails> memberDetails = members.stream()
                .map(member -> toMemberDetails(member, users.get(member.getUserId())))
                .toList();
        return new ConversationDetails(conversation.getId(), conversation.getType(),
                titleFor(conversation, members, users, viewerId), conversation.isOnlyAdminsCanPost(),
                memberDetails, conversation.getCreatedAt());
    }

    /** A group shows its name; a direct chat shows the other person's name. */
    private static String titleFor(Conversation conversation, List<ConversationMember> members,
                                   Map<UUID, User> users, UUID viewerId) {
        if (conversation.isGroup()) {
            return conversation.getName();
        }
        return members.stream()
                .map(ConversationMember::getUserId)
                .filter(userId -> !userId.equals(viewerId))
                .map(users::get)
                .map(User::getName)
                .findFirst()
                .orElse("(just you)");
    }

    private Map<UUID, User> usersOf(List<ConversationMember> members) {
        List<UUID> userIds = members.stream().map(ConversationMember::getUserId).toList();
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private static MemberDetails toMemberDetails(ConversationMember member, User user) {
        return new MemberDetails(member.getUserId(), user.getName(), user.getUsername(), member.getRole());
    }
}
