package com.cipherly.server.message.rule;

import com.cipherly.common.message.MessageType;
import com.cipherly.server.error.BusinessRuleException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Clients may only send TEXT. SYSTEM messages come from the server; ENCRYPTED needs secure chats. */
@Component
@Order(RuleOrder.MESSAGE_TYPE)
public class ClientMessageTypeRule implements MessageRule {

    @Override
    public void check(MessageContext context) {
        MessageType type = context.request().type();
        if (type != MessageType.TEXT) {
            throw new BusinessRuleException("Clients cannot send messages of type " + type);
        }
    }
}
