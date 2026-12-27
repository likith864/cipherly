package com.cipherly.server.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * Keeps clients to the destinations meant for them. Logging in is checked earlier, by Spring
 * Security on the WebSocket handshake.
 * SUBSCRIBE only to your own queues (/user/queue/...), so nobody can listen in on someone else;
 * SEND only to /app/..., so every message goes through the controllers and their rules, never
 * straight into the broker.
 * Anything else is dropped and logged.
 */
@Component
public class StompDestinationGuard implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompDestinationGuard.class);
    private static final String USER_DESTINATION_PREFIX = "/user/";
    private static final String APPLICATION_PREFIX = "/app/";

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        String destination = accessor.getDestination();
        boolean allowed = switch (accessor.getCommand()) {
            case SUBSCRIBE -> startsWith(destination, USER_DESTINATION_PREFIX);
            case SEND -> startsWith(destination, APPLICATION_PREFIX);
            default -> true;
        };
        if (!allowed) {
            log.warn("Dropped {} to {} from {}", accessor.getCommand(), destination, accessor.getUser());
            return null;
        }
        return message;
    }

    private static boolean startsWith(String destination, String prefix) {
        return destination != null && destination.startsWith(prefix);
    }
}
