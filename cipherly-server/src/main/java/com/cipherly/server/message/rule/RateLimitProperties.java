package com.cipherly.server.message.rule;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** At most {@code maxMessages} per {@code window} per user. Settings under {@code cipherly.messages.rate-limit}. */
@ConfigurationProperties("cipherly.messages.rate-limit")
public record RateLimitProperties(@DefaultValue("20") int maxMessages, @DefaultValue("10s") Duration window) {
}
