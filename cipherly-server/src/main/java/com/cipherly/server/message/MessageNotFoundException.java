package com.cipherly.server.message;

import com.cipherly.server.error.NotFoundException;

public class MessageNotFoundException extends NotFoundException {

    public MessageNotFoundException(long messageId) {
        super("Message not found: " + messageId);
    }

    private MessageNotFoundException(String message) {
        super(message);
    }

    /** For a number within a chat, as users see it: "[#5]". */
    public static MessageNotFoundException numbered(long number) {
        return new MessageNotFoundException("There is no message [#" + number + "] in this chat");
    }
}
