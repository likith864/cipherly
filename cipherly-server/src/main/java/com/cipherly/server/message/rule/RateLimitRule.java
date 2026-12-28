package com.cipherly.server.message.rule;

import com.cipherly.server.error.RateLimitExceededException;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Sliding-window rate limit: remembers when each user's recent messages were sent and rejects a
 * new one if too many fall inside the window. Kept in memory, so it is per server instance and
 * resets on restart; running several servers would need a shared store such as Redis.
 */
@Component
@Order(RuleOrder.RATE_LIMIT)
public class RateLimitRule implements MessageRule {

    private final RateLimitProperties properties;
    private final Map<UUID, Deque<Instant>> recentSendsByUser = new ConcurrentHashMap<>();

    public RateLimitRule(RateLimitProperties properties) {
        this.properties = properties;
    }

    @Override
    public void check(MessageContext context) {
        Deque<Instant> recentSends = recentSendsByUser.computeIfAbsent(context.senderId(), id -> new ArrayDeque<>());
        synchronized (recentSends) {
            forgetSendsBefore(recentSends, context.now().minus(properties.window()));
            if (recentSends.size() >= properties.maxMessages()) {
                throw new RateLimitExceededException("Too many messages. Wait a few seconds and try again");
            }
            recentSends.addLast(context.now());
        }
    }

    private static void forgetSendsBefore(Deque<Instant> recentSends, Instant windowStart) {
        while (!recentSends.isEmpty() && !recentSends.peekFirst().isAfter(windowStart)) {
            recentSends.pollFirst();
        }
    }
}
