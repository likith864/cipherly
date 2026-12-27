package com.cipherly.server.message;

import com.cipherly.common.message.MessageResponse;
import com.cipherly.server.security.CurrentUserId;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/messages")
public class InboxController {

    private final MessageService messageService;

    public InboxController(MessageService messageService) {
        this.messageService = messageService;
    }

    /** Messages that arrived while you were offline. Acknowledge them as DELIVERED afterwards. */
    @GetMapping("/undelivered")
    public List<MessageResponse> getUndelivered(@CurrentUserId UUID userId) {
        return messageService.getUndelivered(userId);
    }
}
