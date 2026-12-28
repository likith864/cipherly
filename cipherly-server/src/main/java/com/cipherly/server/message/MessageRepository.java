package com.cipherly.server.message;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Optional<Message> findBySenderIdAndClientMessageId(UUID senderId, String clientMessageId);

    List<Message> findByConversationIdOrderByIdDesc(UUID conversationId, Limit limit);

    List<Message> findByConversationIdAndIdLessThanOrderByIdDesc(UUID conversationId, long beforeId, Limit limit);

    Optional<Message> findByConversationIdAndNumber(UUID conversationId, long number);
}
