package com.cipherly.client.api;

import com.cipherly.common.message.AckRequest;
import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptResponse;
import java.util.List;
import tools.jackson.core.type.TypeReference;

public final class MessageApi {

    private final HttpJsonClient http;

    public MessageApi(HttpJsonClient http) {
        this.http = http;
    }

    public List<MessageResponse> undelivered() {
        return http.get("/api/messages/undelivered", new TypeReference<>() { });
    }

    public List<ReceiptResponse> receipts(long messageId) {
        return http.get("/api/messages/" + messageId + "/receipts", new TypeReference<>() { });
    }

    public void acknowledge(List<Long> messageIds, DeliveryStatus status) {
        http.post("/api/messages/ack", new AckRequest(messageIds, status));
    }
}
