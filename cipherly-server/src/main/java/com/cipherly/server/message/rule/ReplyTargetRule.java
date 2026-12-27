package com.cipherly.server.message.rule;

import com.cipherly.server.error.BusinessRuleException;
import com.cipherly.server.message.MessageRepository;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** A reply must point at a message in the same conversation. */
@Component
@Order(RuleOrder.REPLY_TARGET)
public class ReplyTargetRule implements MessageRule {

    private final MessageRepository messageRepository;

    public ReplyTargetRule(MessageRepository messageRepository) {
        this.messageRepository = messageRepository;
    }

    @Override
    public void check(MessageContext context) {
        Long replyToId = context.request().replyToMessageId();
        if (replyToId == null) {
            return;
        }
        boolean inSameConversation = messageRepository.findById(replyToId)
                .map(target -> target.isIn(context.conversation().getId()))
                .orElse(false);
        if (!inSameConversation) {
            throw new BusinessRuleException("You can only reply to a message in this conversation");
        }
    }
}
