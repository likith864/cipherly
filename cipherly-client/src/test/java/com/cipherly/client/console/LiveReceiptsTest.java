package com.cipherly.client.console;

import static com.cipherly.common.message.DeliveryStatus.DELIVERED;
import static com.cipherly.common.message.DeliveryStatus.READ;
import static org.assertj.core.api.Assertions.assertThat;

import com.cipherly.common.message.DeliveryStatus;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LiveReceiptsTest {

    private static final UUID GROUP = UUID.randomUUID();

    private final LiveReceipts receipts = new LiveReceipts();
    private final MessageFormatter formatter = new MessageFormatter();

    @Test
    void groupReceiptsAddUpIntoOneLineInsteadOfReplacingEachOther() {
        receipts.record(GROUP, 13, "rahul", DELIVERED);
        receipts.record(GROUP, 13, "asha", DELIVERED);
        receipts.record(GROUP, 13, "rahul", READ);
        Map<String, DeliveryStatus> statuses = receipts.record(GROUP, 13, "ravi", READ);

        assertThat(formatter.receiptSummary(13, statuses, 4))
                .isEqualTo("✓✓ [#13] read by rahul, ravi · delivered to asha  (2 of 4 read)");
    }

    @Test
    void aLateDeliveredNeverUndoesRead() {
        receipts.record(GROUP, 13, "rahul", READ);
        Map<String, DeliveryStatus> statuses = receipts.record(GROUP, 13, "rahul", DELIVERED);

        assertThat(statuses).containsEntry("rahul", READ);
    }

    @Test
    void eachMessageIsTrackedSeparately() {
        receipts.record(GROUP, 13, "rahul", READ);
        Map<String, DeliveryStatus> statuses = receipts.record(GROUP, 14, "asha", DELIVERED);

        assertThat(statuses).containsOnlyKeys("asha");
    }

    @Test
    void openingAnotherChatForgetsTheOldOne() {
        receipts.record(GROUP, 13, "rahul", READ);
        Map<String, DeliveryStatus> statuses = receipts.record(UUID.randomUUID(), 13, "asha", DELIVERED);

        assertThat(statuses).containsOnlyKeys("asha");
    }

    @Test
    void aDirectChatHasNoCount() {
        Map<String, DeliveryStatus> statuses = receipts.record(GROUP, 13, "rahul", READ);

        assertThat(formatter.receiptSummary(13, statuses, 1)).isEqualTo("✓✓ [#13] read by rahul");
    }

    @Test
    void longListsShowThreeNamesAndHowManyMore() {
        Map<String, DeliveryStatus> statuses = Map.of();
        for (String name : new String[] {"a", "b", "c", "d", "e"}) {
            statuses = receipts.record(GROUP, 13, name, DELIVERED);
        }

        assertThat(formatter.receiptSummary(13, statuses, 5))
                .isEqualTo("✓ [#13] delivered to a, b, c +2  (0 of 5 read)");
    }
}
