package com.cipherly.server.receipt;

import static org.assertj.core.api.Assertions.assertThat;

import com.cipherly.common.message.DeliveryStatus;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MessageReceiptTest {

    private static final Instant SENT_AT = Instant.parse("2026-12-27T10:00:00Z");
    private static final Instant LATER = SENT_AT.plusSeconds(5);

    @Test
    void newReceiptStartsAsSent() {
        assertThat(newReceipt().getStatus()).isEqualTo(DeliveryStatus.SENT);
    }

    @Test
    void movesForwardFromSentToDeliveredToRead() {
        MessageReceipt receipt = newReceipt();

        assertThat(receipt.advanceTo(DeliveryStatus.DELIVERED, LATER)).isTrue();
        assertThat(receipt.advanceTo(DeliveryStatus.READ, LATER)).isTrue();
        assertThat(receipt.getStatus()).isEqualTo(DeliveryStatus.READ);
        assertThat(receipt.getUpdatedAt()).isEqualTo(LATER);
    }

    @Test
    void canSkipStraightFromSentToRead() {
        MessageReceipt receipt = newReceipt();

        assertThat(receipt.advanceTo(DeliveryStatus.READ, LATER)).isTrue();
    }

    @Test
    void readNeverGoesBackToDelivered() {
        MessageReceipt receipt = newReceipt();
        receipt.advanceTo(DeliveryStatus.READ, LATER);

        assertThat(receipt.advanceTo(DeliveryStatus.DELIVERED, LATER.plusSeconds(1))).isFalse();
        assertThat(receipt.getStatus()).isEqualTo(DeliveryStatus.READ);
        assertThat(receipt.getUpdatedAt()).isEqualTo(LATER);
    }

    private static MessageReceipt newReceipt() {
        return MessageReceipt.sent(1L, UUID.randomUUID(), SENT_AT);
    }
}
