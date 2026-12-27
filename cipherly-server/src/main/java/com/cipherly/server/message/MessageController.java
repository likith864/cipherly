package com.cipherly.server.message;

import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.server.message.MessageService.SendResult;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/conversations/{conversationId}/messages")
public class MessageController {

    private final MessageService messageService;

    public MessageController(MessageService messageService) {
        this.messageService = messageService;
    }

    /**
     * The same as the WebSocket destination /app/conversations/{id}/send. 201 for a new message,
     * 200 when a retry returns the message that was already saved.
     */
    @PostMapping
    public ResponseEntity<MessageResponse> send(@PathVariable UUID conversationId,
                                                @Valid @RequestBody SendMessageRequest request,
                                                @CurrentUserId UUID userId) {
        SendResult result = messageService.send(conversationId, userId, request);
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK).body(result.message());
    }

    @GetMapping
    public List<MessageResponse> getHistory(@PathVariable UUID conversationId,
                                            @RequestParam(required = false) Long before,
                                            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int size,
                                            @CurrentUserId UUID userId) {
        return messageService.getHistory(conversationId, userId, before, size);
    }

    /** By its number in the chat (1, 2, 3...), as people see it. */
    @GetMapping("/{number}")
    public MessageResponse getByNumber(@PathVariable UUID conversationId, @PathVariable long number,
                                       @CurrentUserId UUID userId) {
        return messageService.getByNumber(conversationId, userId, number);
    }
}
