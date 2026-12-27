package com.cipherly.server.receipt;

import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.ReceiptResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.server.error.BusinessRuleException;
import com.cipherly.server.error.ForbiddenException;
import com.cipherly.server.message.Message;
import com.cipherly.server.message.MessageNotFoundException;
import com.cipherly.server.message.MessageRepository;
import com.cipherly.server.user.User;
import com.cipherly.server.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ReceiptService {

    private final MessageReceiptRepository receiptRepository;
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ReceiptService(MessageReceiptRepository receiptRepository, MessageRepository messageRepository,
                          UserRepository userRepository, ApplicationEventPublisher events, Clock clock) {
        this.receiptRepository = receiptRepository;
        this.messageRepository = messageRepository;
        this.userRepository = userRepository;
        this.events = events;
        this.clock = clock;
    }

    /** Every recipient of a new message starts at SENT. */
    public void createSentReceipts(Message message, Collection<UUID> recipientIds) {
        recipientIds.forEach(recipientId ->
                receiptRepository.save(MessageReceipt.sent(message.getId(), recipientId, message.getCreatedAt())));
    }

    /** A recipient confirms messages reached their device (DELIVERED) or were seen (READ). */
    public void acknowledge(UUID userId, Collection<Long> messageIds, DeliveryStatus status) {
        if (status == DeliveryStatus.SENT) {
            throw new BusinessRuleException("Acknowledge with DELIVERED or READ");
        }
        Instant now = clock.instant();
        List<MessageReceipt> changed = receiptRepository.findByUserIdAndMessageIdIn(userId, messageIds).stream()
                .filter(receipt -> receipt.advanceTo(status, now))
                .toList();
        publishChanges(changed, status, now);
    }

    /** Opening a conversation marks everything in it as READ, in one bulk update. */
    public void markConversationRead(UUID conversationId, UUID userId) {
        List<MessageReceipt> unread = receiptRepository.findInConversationNotYet(
                conversationId, userId, DeliveryStatus.READ);
        if (unread.isEmpty()) {
            return;
        }
        Instant now = clock.instant();
        receiptRepository.updateStatus(unread.stream().map(MessageReceipt::getId).toList(), DeliveryStatus.READ, now);
        publishChanges(unread, DeliveryStatus.READ, now);
    }

    /** Ids of messages that never reached this user's device, oldest first. */
    @Transactional(readOnly = true)
    public List<Long> findUndeliveredMessageIds(UUID userId, int limit) {
        return receiptRepository.findByUserIdAndStatusOrderByMessageId(userId, DeliveryStatus.SENT, Limit.of(limit))
                .stream()
                .map(MessageReceipt::getMessageId)
                .toList();
    }

    /**
     * Furthest along first (read, then delivered, then not yet delivered), and within each, whoever
     * got there first. The usernames break ties, so the order never depends on random user ids.
     */
    private static final Comparator<ReceiptResponse> FURTHEST_ALONG_FIRST =
            Comparator.comparing(ReceiptResponse::status).reversed()
                    .thenComparing(ReceiptResponse::updatedAt)
                    .thenComparing(ReceiptResponse::username);

    /** The "read by" list. Only the message's sender may see it. */
    @Transactional(readOnly = true)
    public List<ReceiptResponse> getReceipts(long messageId, UUID viewerId) {
        Message message = messageRepository.findById(messageId)
                .orElseThrow(() -> new MessageNotFoundException(messageId));
        if (!message.getSenderId().equals(viewerId)) {
            throw new ForbiddenException("Only the sender can see who received a message");
        }
        List<MessageReceipt> receipts = receiptRepository.findByMessageIdOrderByUserId(messageId);
        Map<UUID, User> users = userRepository.findAllById(receipts.stream().map(MessageReceipt::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return receipts.stream()
                .map(receipt -> new ReceiptResponse(receipt.getUserId(),
                        users.get(receipt.getUserId()).getUsername(), receipt.getStatus(), receipt.getUpdatedAt()))
                .sorted(FURTHEST_ALONG_FIRST)
                .toList();
    }

    private void publishChanges(List<MessageReceipt> receipts, DeliveryStatus status, Instant at) {
        if (receipts.isEmpty()) {
            return;
        }
        Map<Long, Message> messages = messageRepository
                .findAllById(receipts.stream().map(MessageReceipt::getMessageId).distinct().toList())
                .stream().collect(Collectors.toMap(Message::getId, Function.identity()));
        List<ReceiptsChangedEvent.Change> changes = receipts.stream()
                .map(receipt -> {
                    Message message = messages.get(receipt.getMessageId());
                    ReceiptUpdate update = new ReceiptUpdate(message.getId(), message.getNumber(),
                            message.getConversationId(), receipt.getUserId(), status, at);
                    return new ReceiptsChangedEvent.Change(message.getSenderId(), update);
                })
                .toList();
        events.publishEvent(new ReceiptsChangedEvent(changes));
    }
}
