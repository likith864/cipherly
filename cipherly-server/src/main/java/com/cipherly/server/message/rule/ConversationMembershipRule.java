package com.cipherly.server.message.rule;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Only members of a conversation can send messages to it. */
@Component
@Order(RuleOrder.MEMBERSHIP)
public class ConversationMembershipRule implements MessageRule {

    @Override
    public void check(MessageContext context) {
        context.member();
    }
}
