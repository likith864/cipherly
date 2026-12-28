package com.cipherly.server.message.rule;

import com.cipherly.common.message.MessageType;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.server.error.BusinessRuleException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Secure chats take only ENCRYPTED messages, with everything needed to decrypt and check them;
 * other chats take only TEXT. SYSTEM messages come from the server, never from clients.
 * The server can't read an encrypted message, so this is all it can check about one.
 */
@Component
@Order(RuleOrder.MESSAGE_TYPE)
public class ClientMessageTypeRule implements MessageRule {

    @Override
    public void check(MessageContext context) {
        SendMessageRequest request = context.request();
        MessageType allowed = context.conversation().isSecure() ? MessageType.ENCRYPTED : MessageType.TEXT;
        if (request.type() != allowed) {
            throw new BusinessRuleException(context.conversation().isSecure()
                    ? "Messages in a secure chat must be ENCRYPTED"
                    : "Clients cannot send messages of type " + request.type() + " in this chat");
        }
        if (allowed == MessageType.TEXT) {
            require(!isBlank(request.content()), "A message needs content");
            require(request.ciphertext() == null, "Plain messages cannot carry ciphertext");
        } else {
            require(!isBlank(request.ciphertext()) && !isBlank(request.sessionId())
                            && request.messageIndex() != null && !isBlank(request.signature()),
                    "An encrypted message needs ciphertext, sessionId, messageIndex and signature");
            require(request.content() == null, "An encrypted message cannot carry plain content");
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new BusinessRuleException(message);
        }
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
