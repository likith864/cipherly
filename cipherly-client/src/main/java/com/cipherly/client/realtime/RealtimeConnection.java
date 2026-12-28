package com.cipherly.client.realtime;

import com.cipherly.common.conversation.MembershipEvent;
import com.cipherly.common.message.AckRequest;
import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.common.realtime.Destinations;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/** The live link to the server: subscribes to this user's queues and turns frames into DTOs. */
public final class RealtimeConnection implements LiveChannel {

    private final URI webSocketUrl;
    private final JsonMapper jsonMapper;
    private StompClient stompClient;
    /** True only while a connection is up, so senders fall back to HTTP the moment it drops. */
    private volatile boolean open;
    /** Counts connections, so a late close of an old one can't mark the newer one as down. */
    private int generation;

    public RealtimeConnection(URI serverUrl, JsonMapper jsonMapper) {
        this.webSocketUrl = URI.create(serverUrl.toString().replaceFirst("^http", "ws") + Destinations.ENDPOINT);
        this.jsonMapper = jsonMapper;
    }

    @Override
    public synchronized void connect(String token, RealtimeListener listener) {
        int thisConnection = ++generation;
        open = false;
        stompClient = new StompClient((destination, body) -> dispatch(destination, body, listener),
                () -> closed(thisConnection, listener));
        stompClient.connect(webSocketUrl, token);
        stompClient.subscribe(Destinations.MESSAGES);
        stompClient.subscribe(Destinations.RECEIPTS);
        stompClient.subscribe(Destinations.ERRORS);
        stompClient.subscribe(Destinations.TO_DEVICE);
        stompClient.subscribe(Destinations.MEMBERSHIP);
        open = true;
    }

    /** Only a drop of the current connection counts; one closed on purpose or replaced is ignored. */
    private void closed(int connection, RealtimeListener listener) {
        synchronized (this) {
            if (connection != generation || !open) {
                return;
            }
            open = false;
        }
        listener.onDisconnected();
    }

    public boolean isConnected() {
        return open;
    }

    public void send(UUID conversationId, SendMessageRequest request) {
        stompClient.send(Destinations.send(conversationId), jsonMapper.writeValueAsString(request));
    }

    public void acknowledge(List<Long> messageIds, DeliveryStatus status) {
        stompClient.send(Destinations.ACK, jsonMapper.writeValueAsString(new AckRequest(messageIds, status)));
    }

    @Override
    public synchronized void disconnect() {
        open = false; // first, so the close that follows is not reported as a drop
        if (stompClient != null) {
            stompClient.disconnect();
        }
    }

    private void dispatch(String destination, String body, RealtimeListener listener) {
        switch (destination) {
            case Destinations.MESSAGES -> listener.onMessage(jsonMapper.readValue(body, MessageResponse.class));
            case Destinations.RECEIPTS -> listener.onReceipt(jsonMapper.readValue(body, ReceiptUpdate.class));
            case Destinations.ERRORS -> listener.onError(jsonMapper.readValue(body, RealtimeError.class));
            case Destinations.TO_DEVICE -> listener.onKeyShare(jsonMapper.readValue(body, ToDeviceMessage.class));
            case Destinations.MEMBERSHIP ->
                    listener.onMembershipChanged(jsonMapper.readValue(body, MembershipEvent.class));
            default -> {
                // Not subscribed to anything else.
            }
        }
    }
}
