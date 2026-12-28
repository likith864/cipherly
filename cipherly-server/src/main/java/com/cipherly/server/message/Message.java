package com.cipherly.server.message;

import com.cipherly.common.message.MessageType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "messages")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    /** 1, 2, 3... within the conversation; what users see. The id is unique across all chats. */
    @Column(name = "message_number", nullable = false)
    private long number;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "client_message_id", nullable = false, length = 64)
    private String clientMessageId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private MessageType type;

    @Column(nullable = false, length = 8000)
    private String content;

    @Column(name = "reply_to_id")
    private Long replyToId;

    /** The replied-to message's number, copied when the reply is sent; numbers never change. */
    @Column(name = "reply_to_number")
    private Long replyToNumber;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** ENCRYPTED only: which of the sender's sessions encrypted it, and where in its ratchet. */
    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "message_index")
    private Long messageIndex;

    @Column(length = 200)
    private String signature;

    protected Message() {
    }

    /** A message that is not a reply. */
    public Message(UUID conversationId, long number, UUID senderId, String clientMessageId, MessageType type,
                   String content, Instant createdAt) {
        this.conversationId = conversationId;
        this.number = number;
        this.senderId = senderId;
        this.clientMessageId = clientMessageId;
        this.type = type;
        this.content = content;
        this.createdAt = createdAt;
    }

    /** Makes this message a reply to {@code target}. */
    public void replyTo(Message target) {
        this.replyToId = target.getId();
        this.replyToNumber = target.getNumber();
    }

    /** For ENCRYPTED messages, whose content is the ciphertext: what members need to decrypt and check it. */
    public void encryptedWith(String sessionId, long messageIndex, String signature) {
        this.sessionId = sessionId;
        this.messageIndex = messageIndex;
        this.signature = signature;
    }

    public boolean isIn(UUID conversationId) {
        return this.conversationId.equals(conversationId);
    }

    public Long getId() {
        return id;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public UUID getSenderId() {
        return senderId;
    }

    public String getClientMessageId() {
        return clientMessageId;
    }

    public MessageType getType() {
        return type;
    }

    public String getContent() {
        return content;
    }

    public Long getReplyToId() {
        return replyToId;
    }

    public long getNumber() {
        return number;
    }

    public Long getReplyToNumber() {
        return replyToNumber;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getSessionId() {
        return sessionId;
    }

    public Long getMessageIndex() {
        return messageIndex;
    }

    public String getSignature() {
        return signature;
    }
}
