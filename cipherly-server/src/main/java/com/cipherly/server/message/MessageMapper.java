package com.cipherly.server.message;

import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.server.user.User;
import com.cipherly.server.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class MessageMapper {

    private static final String UNKNOWN_SENDER = "(deleted user)";

    private final UserRepository userRepository;

    public MessageMapper(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public MessageResponse toResponse(Message message) {
        return toResponses(List.of(message)).getFirst();
    }

    /** Looks up all senders in one query instead of one query per message. */
    public List<MessageResponse> toResponses(List<Message> messages) {
        List<UUID> senderIds = messages.stream().map(Message::getSenderId).distinct().toList();
        Map<UUID, String> usernames = userRepository.findAllById(senderIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
        return messages.stream()
                .map(message -> toResponse(message, usernames.getOrDefault(message.getSenderId(), UNKNOWN_SENDER)))
                .toList();
    }

    /** An ENCRYPTED message's stored content is its ciphertext, so it goes out as ciphertext, never as content. */
    private static MessageResponse toResponse(Message message, String senderUsername) {
        boolean encrypted = message.getType() == MessageType.ENCRYPTED;
        return new MessageResponse(message.getId(), message.getNumber(), message.getConversationId(),
                message.getClientMessageId(), message.getSenderId(), senderUsername, message.getType(),
                encrypted ? null : message.getContent(), message.getReplyToId(), message.getReplyToNumber(),
                message.getCreatedAt(), encrypted ? message.getContent() : null, message.getSessionId(),
                message.getMessageIndex(), message.getSignature());
    }
}
