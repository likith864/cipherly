package com.cipherly.server.receipt;

import com.cipherly.common.message.DeliveryStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageReceiptRepository extends JpaRepository<MessageReceipt, Long> {

    List<MessageReceipt> findByMessageIdOrderByUserId(long messageId);

    List<MessageReceipt> findByUserIdAndMessageIdIn(UUID userId, Collection<Long> messageIds);

    List<MessageReceipt> findByUserIdAndStatusOrderByMessageId(UUID userId, DeliveryStatus status, Limit limit);

    @Query("""
            select r from MessageReceipt r
            where r.userId = :userId
              and r.status <> :status
              and r.messageId in (select m.id from Message m where m.conversationId = :conversationId)
            """)
    List<MessageReceipt> findInConversationNotYet(@Param("conversationId") UUID conversationId,
                                                  @Param("userId") UUID userId,
                                                  @Param("status") DeliveryStatus status);

    /** One UPDATE statement for all the given receipts, instead of one per receipt. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update MessageReceipt r set r.status = :status, r.updatedAt = :at where r.id in :ids")
    int updateStatus(@Param("ids") Collection<Long> ids, @Param("status") DeliveryStatus status,
                     @Param("at") Instant at);
}
