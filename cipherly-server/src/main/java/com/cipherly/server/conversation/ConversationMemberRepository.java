package com.cipherly.server.conversation;

import com.cipherly.common.conversation.MemberRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationMemberRepository extends JpaRepository<ConversationMember, UUID> {

    Optional<ConversationMember> findByConversationIdAndUserId(UUID conversationId, UUID userId);

    boolean existsByConversationIdAndUserId(UUID conversationId, UUID userId);

    List<ConversationMember> findByConversationIdOrderByJoinedAt(UUID conversationId);

    long countByConversationId(UUID conversationId);

    long countByConversationIdAndRole(UUID conversationId, MemberRole role);
}
