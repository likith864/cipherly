package com.cipherly.server.todevice;

import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceItem;
import com.cipherly.common.todevice.ToDeviceMessage;
import com.cipherly.server.conversation.ConversationAccess;
import com.cipherly.server.conversation.ConversationMemberRepository;
import com.cipherly.server.error.BusinessRuleException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stores sealed key shares and hands them to their recipients: live if they are online, otherwise
 * when they next ask. A share stays until the recipient's device acknowledges it.
 */
@Service
@Transactional
public class ToDeviceService {

    private static final int MAX_PENDING = 500;

    private final ToDeviceRepository repository;
    private final ConversationAccess access;
    private final ConversationMemberRepository memberRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ToDeviceService(ToDeviceRepository repository, ConversationAccess access,
                           ConversationMemberRepository memberRepository, ApplicationEventPublisher events,
                           Clock clock) {
        this.repository = repository;
        this.access = access;
        this.memberRepository = memberRepository;
        this.events = events;
        this.clock = clock;
    }

    /** Only members can share keys, and only with other members of the same chat. */
    public void send(UUID senderId, SendToDeviceRequest request) {
        UUID conversationId = request.conversationId();
        access.requireMember(conversationId, senderId);
        request.messages().forEach(item -> requireRecipient(conversationId, senderId, item.recipientId()));

        Instant now = clock.instant();
        for (ToDeviceItem item : request.messages()) {
            ToDeviceRecord saved = repository.save(
                    new ToDeviceRecord(senderId, item.recipientId(), conversationId, item.ciphertext(), now));
            events.publishEvent(new ToDeviceSentEvent(item.recipientId(), toMessage(saved)));
        }
    }

    @Transactional(readOnly = true)
    public List<ToDeviceMessage> pending(UUID recipientId) {
        return repository.findByRecipientIdAndDeliveredAtIsNullOrderById(recipientId, Limit.of(MAX_PENDING))
                .stream()
                .map(ToDeviceService::toMessage)
                .toList();
    }

    /** Ids that aren't this user's are ignored, so nobody can clear someone else's queue. */
    public void acknowledge(UUID recipientId, List<Long> ids) {
        Instant now = clock.instant();
        repository.findByRecipientIdAndIdIn(recipientId, ids).forEach(share -> share.markDelivered(now));
    }

    private void requireRecipient(UUID conversationId, UUID senderId, UUID recipientId) {
        if (recipientId.equals(senderId)) {
            throw new BusinessRuleException("Key shares are for other members, not yourself");
        }
        if (!memberRepository.existsByConversationIdAndUserId(conversationId, recipientId)) {
            throw new BusinessRuleException("Key shares can only go to members of this chat: " + recipientId);
        }
    }

    private static ToDeviceMessage toMessage(ToDeviceRecord share) {
        return new ToDeviceMessage(share.getId(), share.getSenderId(), share.getConversationId(),
                share.getCiphertext(), share.getCreatedAt());
    }
}
