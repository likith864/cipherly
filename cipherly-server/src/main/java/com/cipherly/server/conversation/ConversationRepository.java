package com.cipherly.server.conversation;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConversationRepository extends JpaRepository<Conversation, UUID> {

    Optional<Conversation> findByDirectKey(String directKey);

    /**
     * SELECT ... FOR UPDATE: other transactions that ask for this row wait until ours commits.
     * Used to hand out message numbers one at a time.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Conversation c where c.id = :id")
    Optional<Conversation> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select c from Conversation c
            where c.id in (select m.conversationId from ConversationMember m where m.userId = :userId)
            order by c.lastActivityAt desc, c.id
            """)
    Page<Conversation> findAllForMember(@Param("userId") UUID userId, Pageable pageable);
}
