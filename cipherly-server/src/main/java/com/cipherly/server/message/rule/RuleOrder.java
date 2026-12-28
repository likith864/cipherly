package com.cipherly.server.message.rule;

/** The order the rules run in. Cheap checks first; the rate limit last, so rejected messages do not count. */
final class RuleOrder {

    static final int MEMBERSHIP = 10;
    static final int POSTING_PERMISSION = 20;
    static final int MESSAGE_TYPE = 30;
    static final int REPLY_TARGET = 40;
    static final int RATE_LIMIT = 100;

    private RuleOrder() {
    }
}
