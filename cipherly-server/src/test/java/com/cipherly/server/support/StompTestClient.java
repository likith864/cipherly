package com.cipherly.server.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A tiny STOMP client over the JDK's WebSocket, for tests. It writes and reads raw STOMP frames:
 * a command line, header lines, a blank line, the body, then a NUL character.
 */
public final class StompTestClient implements AutoCloseable {

    private static final char FRAME_END = '\0';
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    /** Time for the server to register a subscription before the test triggers a message. */
    private static final Duration SUBSCRIBE_SETTLE_TIME = Duration.ofMillis(300);

    private final BlockingQueue<Frame> frames = new LinkedBlockingQueue<>();
    private final AtomicInteger nextSubscriptionId = new AtomicInteger();
    /** Completed with the close code when the server closes the connection. */
    private final CompletableFuture<Integer> closeCode = new CompletableFuture<>();
    private final WebSocket webSocket;

    private StompTestClient(int port, String token) {
        this.webSocket = HttpClient.newHttpClient().newWebSocketBuilder()
                .header("Authorization", "Bearer " + token)
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws"), new FrameCollector(frames, closeCode))
                .join();
    }

    /** Waits for the server to close the connection and returns its close code. */
    public int awaitClose(Duration wait) throws Exception {
        try {
            return closeCode.get(wait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new AssertionError("The server did not close the connection within " + wait);
        }
    }

    /**
     * Opens the WebSocket, sending the token with the handshake as the real client does.
     * Throws a CompletionException if the server refuses the handshake.
     */
    public static StompTestClient open(int port, String token) {
        return new StompTestClient(port, token);
    }

    /** Starts the STOMP session; returns the server's reply (CONNECTED or ERROR). */
    public Frame connect() throws InterruptedException {
        sendFrame("CONNECT\naccept-version:1.2\nhost:localhost\n\n");
        return nextFrame();
    }

    /** Returns the subscription id, which MESSAGE frames for it carry in their "subscription" header. */
    public String subscribe(String destination) throws InterruptedException {
        String id = "sub-" + nextSubscriptionId.getAndIncrement();
        sendFrame("SUBSCRIBE\nid:" + id + "\ndestination:" + destination + "\n\n");
        Thread.sleep(SUBSCRIBE_SETTLE_TIME.toMillis());
        return id;
    }

    public void send(String destination, String json) {
        sendFrame("SEND\ndestination:" + destination + "\ncontent-type:application/json\n\n" + json);
    }

    /** Waits for the next MESSAGE frame on the given subscription, skipping any others. */
    public Frame awaitMessage(String subscriptionId) throws InterruptedException {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (frame != null && frame.command().equals("MESSAGE")
                    && subscriptionId.equals(frame.headers().get("subscription"))) {
                return frame;
            }
        }
        throw new AssertionError("No message arrived on " + subscriptionId + " within " + TIMEOUT);
    }

    /** Fails if a MESSAGE arrives on the subscription within the given time. */
    public void assertNoMessage(String subscriptionId, Duration wait) throws InterruptedException {
        long deadline = System.nanoTime() + wait.toNanos();
        while (System.nanoTime() < deadline) {
            Frame frame = frames.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (frame != null && frame.command().equals("MESSAGE")
                    && subscriptionId.equals(frame.headers().get("subscription"))) {
                throw new AssertionError("Expected no message on " + subscriptionId + " but got: " + frame.body());
            }
        }
    }

    /** Waits for any frame, such as ERROR. */
    public Frame nextFrame() throws InterruptedException {
        Frame frame = frames.poll(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        if (frame == null) {
            throw new AssertionError("No frame arrived within " + TIMEOUT);
        }
        return frame;
    }

    @Override
    public void close() {
        webSocket.abort();
    }

    private void sendFrame(String frameWithoutEnd) {
        webSocket.sendText(frameWithoutEnd + FRAME_END, true).join();
    }

    public record Frame(String command, Map<String, String> headers, String body) {

        static Frame parse(String raw) {
            int bodyStart = raw.indexOf("\n\n");
            String head = bodyStart < 0 ? raw : raw.substring(0, bodyStart);
            String body = bodyStart < 0 ? "" : raw.substring(bodyStart + 2);
            String[] lines = head.split("\n");
            Map<String, String> headers = new LinkedHashMap<>();
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0) {
                    headers.putIfAbsent(lines[i].substring(0, colon), lines[i].substring(colon + 1));
                }
            }
            return new Frame(lines[0], headers, body);
        }
    }

    /** Joins text pieces from the socket and splits them into frames at each NUL. */
    private static final class FrameCollector implements WebSocket.Listener {

        private final BlockingQueue<Frame> frames;
        private final CompletableFuture<Integer> closeCode;
        private final StringBuilder buffer = new StringBuilder();

        private FrameCollector(BlockingQueue<Frame> frames, CompletableFuture<Integer> closeCode) {
            this.frames = frames;
            this.closeCode = closeCode;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            closeCode.complete(statusCode);
            return null;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            int end;
            while ((end = buffer.indexOf(String.valueOf(FRAME_END))) >= 0) {
                String raw = buffer.substring(0, end).replace("\r", "").stripLeading();
                buffer.delete(0, end + 1);
                if (!raw.isEmpty()) {
                    frames.add(Frame.parse(raw));
                }
            }
            webSocket.request(1);
            return null;
        }
    }
}
