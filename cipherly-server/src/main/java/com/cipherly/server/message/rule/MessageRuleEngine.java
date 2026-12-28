package com.cipherly.server.message.rule;

import java.util.List;
import org.springframework.stereotype.Component;

/** Runs every {@link MessageRule}. Spring finds all rule beans and sorts them by {@code @Order}. */
@Component
public class MessageRuleEngine {

    private final List<MessageRule> rules;

    public MessageRuleEngine(List<MessageRule> rules) {
        this.rules = List.copyOf(rules);
    }

    public void check(MessageContext context) {
        rules.forEach(rule -> rule.check(context));
    }
}
