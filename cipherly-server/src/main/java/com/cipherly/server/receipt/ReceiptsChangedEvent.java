package com.cipherly.server.receipt;

import com.cipherly.common.message.ReceiptUpdate;
import java.util.List;
import java.util.UUID;

/** Published when recipients' statuses move forward, so each message's sender can be told live. */
public record ReceiptsChangedEvent(List<Change> changes) {

    public record Change(UUID senderId, ReceiptUpdate update) {
    }
}
