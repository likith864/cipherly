package com.cipherly.server.receipt;

import com.cipherly.common.message.DeliveryStatus;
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

/** One recipient's delivery status for one message. */
@Entity
@Table(name = "message_receipts")
public class MessageReceipt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "message_id", nullable = false)
    private Long messageId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 10)
    private DeliveryStatus status;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MessageReceipt() {
    }

    public static MessageReceipt sent(long messageId, UUID recipientId, Instant at) {
        MessageReceipt receipt = new MessageReceipt();
        receipt.messageId = messageId;
        receipt.userId = recipientId;
        receipt.status = DeliveryStatus.SENT;
        receipt.updatedAt = at;
        return receipt;
    }

    /**
     * Moves the status forward. Returns false, and changes nothing, if {@code next} is not ahead
     * of the current status, so a READ message never goes back to DELIVERED.
     */
    public boolean advanceTo(DeliveryStatus next, Instant at) {
        if (!status.canAdvanceTo(next)) {
            return false;
        }
        this.status = next;
        this.updatedAt = at;
        return true;
    }

    public Long getId() {
        return id;
    }

    public Long getMessageId() {
        return messageId;
    }

    public UUID getUserId() {
        return userId;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
