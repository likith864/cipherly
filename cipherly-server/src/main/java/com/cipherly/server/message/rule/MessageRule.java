package com.cipherly.server.message.rule;

/**
 * One business check that every new message must pass. A rule throws an exception to reject
 * the message. To add a check, write a new class that implements this; no existing code changes.
 * The {@code @Order} annotation on each rule decides when it runs.
 */
public interface MessageRule {

    void check(MessageContext context);
}
