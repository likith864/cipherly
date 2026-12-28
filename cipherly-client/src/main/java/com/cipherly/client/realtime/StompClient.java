package com.cipherly.client.realtime;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/**
 * A minimal STOMP 1.2 client over the JDK's WebSocket. The only class that knows the frame format.
 * Incoming MESSAGE frames are handed to {@code onMessage} with the destination they were subscribed to.
 */
public final class StompClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final Map<String, String> destinationsBySubscription = new ConcurrentHashMap<>();
    private final AtomicInteger nextSubscriptionId = new AtomicInteger();
    private final CompletableFuture<StompFrame> connectReply = new CompletableFuture<>();
    private final BiConsumer<String, String> onMessage;
    private final Runnable onClosed;
    private WebSocket webSocket;

    /**
     * @param onMessage called with (subscribed destination, body) for each MESSAGE frame
     * @param onClosed  called once if the connection drops
     */
    public StompClient(BiConsumer<String, String> onMessage, Runnable onClosed) {
        this.onMessage = onMessage;
        this.onClosed = onClosed;
    }

    /**
     * Opens the WebSocket, sending the token with the handshake (the server checks it like any
     * other request), then starts the STOMP session. Throws if the server refuses.
     */
    public void connect(URI webSocketUrl, String token) {
        webSocket = openSocket(webSocketUrl, token);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("accept-version", "1.2");
        headers.put("host", webSocketUrl.getHost());
        sendFrame(StompFrame.of("CONNECT", headers, ""));

        StompFrame reply = awaitConnectReply();
        if (!reply.command().equals("CONNECTED")) {
            disconnect();
            throw new IllegalStateException("Server refused the connection: " + reply.header("message"));
        }
    }

    public void subscribe(String destination) {
        String id = "sub-" + nextSubscriptionId.getAndIncrement();
        destinationsBySubscription.put(id, destination);
        sendFrame(StompFrame.of("SUBSCRIBE", Map.of("id", id, "destination", destination), ""));
    }

    public void send(String destination, String json) {
        sendFrame(StompFrame.of("SEND", Map.of("destination", destination, "content-type", "application/json"), json));
    }

    public void disconnect() {
        if (webSocket != null && !webSocket.isOutputClosed()) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
        }
    }

    private WebSocket openSocket(URI webSocketUrl, String token) {
        try {
            return HttpClient.newHttpClient().newWebSocketBuilder()
                    .connectTimeout(CONNECT_TIMEOUT)
                    .header("Authorization", "Bearer " + token)
                    .buildAsync(webSocketUrl, new Listener())
                    .join();
        } catch (CompletionException e) {
            if (e.getCause() instanceof WebSocketHandshakeException) {
                throw new IllegalStateException("The server refused the live connection. Log in again");
            }
            throw new IllegalStateException("Cannot open the live connection: " + e.getCause().getMessage());
        }
    }

    private synchronized void sendFrame(StompFrame frame) {
        webSocket.sendText(frame.serialize(), true).join();
    }

    private StompFrame awaitConnectReply() {
        try {
            return connectReply.get(CONNECT_TIMEOUT.toSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException | ExecutionException e) {
            throw new IllegalStateException("No reply from the server to CONNECT");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while connecting");
        }
    }

    private void handle(StompFrame frame) {
        switch (frame.command()) {
            case "CONNECTED" -> connectReply.complete(frame);
            case "ERROR" -> connectReply.complete(frame);
            case "MESSAGE" -> {
                String destination = destinationsBySubscription.get(frame.header("subscription"));
                if (destination != null) {
                    onMessage.accept(destination, frame.body());
                }
            }
            default -> {
                // RECEIPT and heartbeats are not used.
            }
        }
    }

    /** Joins text pieces from the socket and splits them into frames at each NUL. */
    private final class Listener implements WebSocket.Listener {

        private final StringBuilder buffer = new StringBuilder();

        @Override
        public CompletionStage<?> onText(WebSocket socket, CharSequence data, boolean last) {
            buffer.append(data);
            int end;
            while ((end = buffer.indexOf(String.valueOf(StompFrame.END))) >= 0) {
                String raw = buffer.substring(0, end).replace("\r", "").stripLeading();
                buffer.delete(0, end + 1);
                if (!raw.isEmpty()) {
                    handleSafely(raw);
                }
            }
            socket.request(1);
            return null;
        }

        /**
         * A handler that throws must not stop the connection: without this, socket.request(1)
         * below would be skipped and nothing more would ever arrive, without any error shown.
         */
        private void handleSafely(String raw) {
            try {
                handle(StompFrame.parse(raw));
            } catch (RuntimeException e) {
                System.getLogger(StompClient.class.getName())
                        .log(System.Logger.Level.WARNING, "A live update could not be handled", e);
            }
        }

        @Override
        public CompletionStage<?> onClose(WebSocket socket, int statusCode, String reason) {
            onClosed.run();
            return null;
        }

        @Override
        public void onError(WebSocket socket, Throwable error) {
            connectReply.completeExceptionally(error);
            onClosed.run();
        }
    }
}
