package com.cipherly.server.group;

import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.CreateGroupRequest;
import com.cipherly.common.conversation.MemberRole;
import com.cipherly.server.conversation.Conversation;
import com.cipherly.server.conversation.ConversationAccess;
import com.cipherly.server.conversation.ConversationMapper;
import com.cipherly.server.conversation.ConversationMember;
import com.cipherly.server.conversation.ConversationMemberRepository;
import com.cipherly.server.conversation.ConversationNotFoundException;
import com.cipherly.server.conversation.ConversationRepository;
import com.cipherly.server.error.BusinessRuleException;
import com.cipherly.server.error.NotFoundException;
import com.cipherly.server.user.UserService;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GroupService {

    private final ConversationRepository conversationRepository;
    private final ConversationMemberRepository memberRepository;
    private final ConversationAccess access;
    private final ConversationMapper mapper;
    private final UserService userService;
    private final GroupProperties properties;
    private final Clock clock;

    public GroupService(ConversationRepository conversationRepository, ConversationMemberRepository memberRepository,
                        ConversationAccess access, ConversationMapper mapper, UserService userService,
                        GroupProperties properties, Clock clock) {
        this.conversationRepository = conversationRepository;
        this.memberRepository = memberRepository;
        this.access = access;
        this.mapper = mapper;
        this.userService = userService;
        this.properties = properties;
        this.clock = clock;
    }

    public ConversationDetails createGroup(CreateGroupRequest request, UUID creatorId) {
        List<UUID> memberIds = request.memberIds().stream()
                .distinct()
                .filter(userId -> !userId.equals(creatorId))
                .toList();
        requireWithinSizeLimit(1 + memberIds.size());
        userService.requireUsersExist(memberIds);

        Instant now = clock.instant();
        Conversation group = conversationRepository.save(Conversation.group(request.name().trim(), now));
        memberRepository.save(new ConversationMember(group.getId(), creatorId, MemberRole.ADMIN, now));
        saveMembers(group.getId(), memberIds, now);
        return mapper.toDetails(group, creatorId);
    }

    public ConversationDetails addMembers(UUID groupId, Collection<UUID> userIds, UUID adminId) {
        Conversation group = findGroup(groupId);
        requireAdmin(groupId, adminId);

        List<UUID> newMemberIds = userIds.stream()
                .distinct()
                .filter(userId -> !memberRepository.existsByConversationIdAndUserId(groupId, userId))
                .toList();
        requireWithinSizeLimit(memberRepository.countByConversationId(groupId) + newMemberIds.size());
        userService.requireUsersExist(newMemberIds);

        saveMembers(groupId, newMemberIds, clock.instant());
        return mapper.toDetails(group, adminId);
    }

    public void removeMember(UUID groupId, UUID memberId, UUID adminId) {
        findGroup(groupId);
        requireAdmin(groupId, adminId);
        if (memberId.equals(adminId)) {
            throw new BusinessRuleException("Use leave to remove yourself from a group");
        }
        memberRepository.delete(findMember(groupId, memberId));
    }

    public ConversationDetails changeRole(UUID groupId, UUID memberId, MemberRole newRole, UUID adminId) {
        Conversation group = findGroup(groupId);
        requireAdmin(groupId, adminId);
        ConversationMember member = findMember(groupId, memberId);

        if (member.isAdmin() && newRole == MemberRole.MEMBER) {
            requireAnotherAdmin(groupId, "Promote another member before demoting the last admin");
        }
        member.changeRole(newRole);
        return mapper.toDetails(group, adminId);
    }

    public ConversationDetails changePostingMode(UUID groupId, boolean onlyAdminsCanPost, UUID adminId) {
        Conversation group = findGroup(groupId);
        requireAdmin(groupId, adminId);
        group.changePostingMode(onlyAdminsCanPost);
        return mapper.toDetails(group, adminId);
    }

    public void leave(UUID groupId, UUID userId) {
        findGroup(groupId);
        ConversationMember membership = access.findMembership(groupId, userId);
        boolean othersRemain = memberRepository.countByConversationId(groupId) > 1;
        if (membership.isAdmin() && othersRemain) {
            requireAnotherAdmin(groupId, "Promote another member to admin before leaving");
        }
        memberRepository.delete(membership);
    }

    private Conversation findGroup(UUID groupId) {
        Conversation conversation = access.findConversation(groupId);
        if (!conversation.isGroup()) {
            throw new ConversationNotFoundException(groupId);
        }
        return conversation;
    }

    private void requireAdmin(UUID groupId, UUID userId) {
        if (!access.findMembership(groupId, userId).isAdmin()) {
            throw new NotGroupAdminException();
        }
    }

    private ConversationMember findMember(UUID groupId, UUID memberId) {
        return memberRepository.findByConversationIdAndUserId(groupId, memberId)
                .orElseThrow(() -> new NotFoundException("User is not a member of this group: " + memberId));
    }

    /** A group must always keep at least one admin. */
    private void requireAnotherAdmin(UUID groupId, String message) {
        if (memberRepository.countByConversationIdAndRole(groupId, MemberRole.ADMIN) <= 1) {
            throw new BusinessRuleException(message);
        }
    }

    private void requireWithinSizeLimit(long memberCount) {
        if (memberCount > properties.maxMembers()) {
            throw new BusinessRuleException("A group can have at most " + properties.maxMembers() + " members");
        }
    }

    private void saveMembers(UUID groupId, List<UUID> userIds, Instant joinedAt) {
        userIds.forEach(userId ->
                memberRepository.save(new ConversationMember(groupId, userId, MemberRole.MEMBER, joinedAt)));
    }
}
