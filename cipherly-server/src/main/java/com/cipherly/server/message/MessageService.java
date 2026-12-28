package com.cipherly.server.message;

import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.server.conversation.Conversation;
import com.cipherly.server.conversation.ConversationAccess;
import com.cipherly.server.conversation.ConversationMember;
import com.cipherly.server.conversation.ConversationMemberRepository;
import com.cipherly.server.error.ConflictException;
import com.cipherly.server.message.rule.MessageContext;
import com.cipherly.server.message.rule.MessageRuleEngine;
import com.cipherly.server.receipt.ReceiptService;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MessageService {

    private static final int MAX_UNDELIVERED = 500;

    private final MessageRepository messageRepository;
    private final ConversationMemberRepository memberRepository;
    private final ConversationAccess access;
    private final MessageRuleEngine ruleEngine;
    private final ReceiptService receiptService;
    private final MessageMapper mapper;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public MessageService(MessageRepository messageRepository, ConversationMemberRepository memberRepository,
                          ConversationAccess access, MessageRuleEngine ruleEngine, ReceiptService receiptService,
                          MessageMapper mapper, ApplicationEventPublisher events, Clock clock) {
        this.messageRepository = messageRepository;
        this.memberRepository = memberRepository;
        this.access = access;
        this.ruleEngine = ruleEngine;
        this.receiptService = receiptService;
        this.mapper = mapper;
        this.events = events;
        this.clock = clock;
    }

    public SendResult send(UUID conversationId, UUID senderId, SendMessageRequest request) {
        Optional<Message> previous = messageRepository.findBySenderIdAndClientMessageId(
                senderId, request.clientMessageId());
        if (previous.isPresent()) {
            return resend(previous.get(), conversationId);
        }

        // Locked until this transaction commits, so a second sender in this chat waits here
        // instead of taking the same message number.
        Conversation conversation = access.lockConversation(conversationId);
        Instant now = clock.instant();
        ruleEngine.check(new MessageContext(conversation,
                memberRepository.findByConversationIdAndUserId(conversationId, senderId), senderId, request, now));

        Message message = newMessage(conversation, senderId, request, now);
        if (request.replyToMessageId() != null) {
            // ReplyTargetRule has already checked it exists and is in this chat.
            messageRepository.findById(request.replyToMessageId()).ifPresent(message::replyTo);
        }
        messageRepository.save(message);
        List<UUID> recipientIds = recipientsOf(conversationId, senderId);
        receiptService.createSentReceipts(message, recipientIds);
        conversation.recordActivity(now);

        MessageResponse response = mapper.toResponse(message);
        events.publishEvent(new MessageSentEvent(response, recipientIds));
        return new SendResult(response, true);
    }

    /**
     * Newest messages first, up to {@code size}, older than {@code beforeId} if given. Loading the
     * latest page counts as opening the chat, so it marks the conversation as read.
     */
    public List<MessageResponse> getHistory(UUID conversationId, UUID viewerId, Long beforeId, int size) {
        access.requireMember(conversationId, viewerId);
        List<Message> messages = beforeId == null
                ? messageRepository.findByConversationIdOrderByIdDesc(conversationId, Limit.of(size))
                : messageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(conversationId, beforeId,
                        Limit.of(size));
        if (beforeId == null) {
            receiptService.markConversationRead(conversationId, viewerId);
        }
        return mapper.toResponses(messages);
    }

    /** A message by its number in the chat, as users see it; what /reply 3 and /info 3 need. */
    @Transactional(readOnly = true)
    public MessageResponse getByNumber(UUID conversationId, UUID viewerId, long number) {
        access.requireMember(conversationId, viewerId);
        return messageRepository.findByConversationIdAndNumber(conversationId, number)
                .map(mapper::toResponse)
                .orElseThrow(() -> MessageNotFoundException.numbered(number));
    }

    /**
     * Messages sent while the user was offline. The client calls this after connecting, then
     * acknowledges them as DELIVERED, so they are not returned again.
     */
    @Transactional(readOnly = true)
    public List<MessageResponse> getUndelivered(UUID userId) {
        List<Long> messageIds = receiptService.findUndeliveredMessageIds(userId, MAX_UNDELIVERED);
        List<Message> messages = messageRepository.findAllById(messageIds).stream()
                .sorted(Comparator.comparing(Message::getId))
                .toList();
        return mapper.toResponses(messages);
    }

    /** ClientMessageTypeRule has already checked that the fields this type needs are there. */
    private static Message newMessage(Conversation conversation, UUID senderId, SendMessageRequest request,
                                      Instant now) {
        boolean encrypted = request.type() == MessageType.ENCRYPTED;
        Message message = new Message(conversation.getId(), conversation.nextMessageNumber(), senderId,
                request.clientMessageId(), request.type(), encrypted ? request.ciphertext() : request.content(), now);
        if (encrypted) {
            message.encryptedWith(request.sessionId(), request.messageIndex(), request.signature());
        }
        return message;
    }

    /** A retry of a message that was already saved: return it again rather than saving a copy. */
    private SendResult resend(Message previous, UUID conversationId) {
        if (!previous.isIn(conversationId)) {
            throw new ConflictException("clientMessageId was already used in another conversation");
        }
        return new SendResult(mapper.toResponse(previous), false);
    }

    private List<UUID> recipientsOf(UUID conversationId, UUID senderId) {
        return memberRepository.findByConversationIdOrderByJoinedAt(conversationId).stream()
                .map(ConversationMember::getUserId)
                .filter(userId -> !userId.equals(senderId))
                .toList();
    }

    /** @param created false when this was a retry and the earlier message was returned */
    public record SendResult(MessageResponse message, boolean created) {
    }
}
