package com.cipherly.server.message.rule;

import com.cipherly.server.error.ForbiddenException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** In an admins-only group, only admins can post. */
@Component
@Order(RuleOrder.POSTING_PERMISSION)
public class GroupPostingPermissionRule implements MessageRule {

    @Override
    public void check(MessageContext context) {
        if (context.conversation().isOnlyAdminsCanPost() && !context.member().isAdmin()) {
            throw new ForbiddenException("Only admins can post in this group");
        }
    }
}
