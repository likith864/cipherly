package com.cipherly.common.realtime;

/**
 * Sent to {@code /user/queue/errors} when something the client sent over the WebSocket is rejected.
 *
 * @param destination where the rejected frame was sent, such as /app/conversations/{id}/send
 */
public record RealtimeError(String destination, String detail) {
}
