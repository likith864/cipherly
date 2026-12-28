package com.cipherly.client.console;

import com.cipherly.common.message.DeliveryStatus;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import java.util.UUID;

/**
 * Live receipts for the open chat, per message, so a group's receipts add up into one line instead
 * of each replacing the last. Forgets everything when a different chat is opened. Receipts arrive
 * on the WebSocket thread, so every method is synchronized.
 */
public final class LiveReceipts {

    private UUID chatId;
    /** Per message number: each person's status, in the order they reached it. */
    private final Map<Long, LinkedHashMap<String, DeliveryStatus>> byMessage = new HashMap<>();

    /**
     * Records one person's receipt and returns everyone's for that message so far. A status only
     * moves forward, so a late DELIVERED never undoes READ.
     */
    public synchronized SequencedMap<String, DeliveryStatus> record(UUID chatId, long messageNumber,
                                                                    String username, DeliveryStatus status) {
        if (!chatId.equals(this.chatId)) {
            this.chatId = chatId;
            byMessage.clear();
        }
        LinkedHashMap<String, DeliveryStatus> statuses = byMessage.computeIfAbsent(messageNumber, n -> new LinkedHashMap<>());
        DeliveryStatus current = statuses.get(username);
        if (current == null || status.compareTo(current) > 0) {
            statuses.remove(username); // so the order is the order people reached their latest status
            statuses.put(username, status);
        }
        return new LinkedHashMap<>(statuses);
    }
}
