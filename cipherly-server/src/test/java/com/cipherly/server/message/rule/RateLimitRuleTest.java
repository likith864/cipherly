package com.cipherly.server.message.rule;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.common.message.MessageType;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.server.error.RateLimitExceededException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RateLimitRuleTest {

    private static final Instant START = Instant.parse("2026-12-27T10:00:00Z");
    private static final UUID SENDER = UUID.randomUUID();

    private RateLimitRule rule;

    @BeforeEach
    void setUp() {
        rule = new RateLimitRule(new RateLimitProperties(3, Duration.ofSeconds(10)));
    }

    @Test
    void allowsMessagesUpToTheLimit() {
        assertThatCode(() -> sendAt(START, START.plusSeconds(1), START.plusSeconds(2))).doesNotThrowAnyException();
    }

    @Test
    void rejectsTheMessageOverTheLimit() {
        sendAt(START, START.plusSeconds(1), START.plusSeconds(2));

        assertThatThrownBy(() -> sendAt(START.plusSeconds(3))).isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void allowsSendingAgainOnceOldMessagesLeaveTheWindow() {
        sendAt(START, START.plusSeconds(1), START.plusSeconds(2));

        assertThatCode(() -> sendAt(START.plusSeconds(10))).doesNotThrowAnyException();
    }

    @Test
    void countsEachUserSeparately() {
        sendAt(START, START.plusSeconds(1), START.plusSeconds(2));

        assertThatCode(() -> rule.check(contextAt(START.plusSeconds(3), UUID.randomUUID())))
                .doesNotThrowAnyException();
    }

    private void sendAt(Instant... times) {
        for (Instant time : times) {
            rule.check(contextAt(time, SENDER));
        }
    }

    private static MessageContext contextAt(Instant now, UUID senderId) {
        SendMessageRequest request = new SendMessageRequest(UUID.randomUUID().toString(), MessageType.TEXT, "hi", null);
        return new MessageContext(null, Optional.empty(), senderId, request, now);
    }
}
