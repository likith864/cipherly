package com.cipherly.server.conversation;

import com.cipherly.server.error.ForbiddenException;

public class NotConversationMemberException extends ForbiddenException {

    public NotConversationMemberException() {
        super("You are not a member of this conversation");
    }
}
