package com.cipherly.server.todevice;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A sealed key share on its way to one device. The server can't open it. */
@Entity
@Table(name = "to_device_messages")
public class ToDeviceRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    @Column(name = "recipient_id", nullable = false)
    private UUID recipientId;

    @Column(name = "conversation_id", nullable = false)
    private UUID conversationId;

    @Column(nullable = false, length = 4000)
    private String ciphertext;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    protected ToDeviceRecord() {
    }

    public ToDeviceRecord(UUID senderId, UUID recipientId, UUID conversationId, String ciphertext, Instant createdAt) {
        this.senderId = senderId;
        this.recipientId = recipientId;
        this.conversationId = conversationId;
        this.ciphertext = ciphertext;
        this.createdAt = createdAt;
    }

    public void markDelivered(Instant at) {
        if (deliveredAt == null) {
            deliveredAt = at;
        }
    }

    public Long getId() {
        return id;
    }

    public UUID getSenderId() {
        return senderId;
    }

    public UUID getRecipientId() {
        return recipientId;
    }

    public UUID getConversationId() {
        return conversationId;
    }

    public String getCiphertext() {
        return ciphertext;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
