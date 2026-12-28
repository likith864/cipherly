package com.cipherly.server.conversation;

import com.cipherly.common.PageResponse;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.CreateConversationRequest;
import com.cipherly.server.conversation.ConversationService.DirectChatResult;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    /** 201 when a new chat is created, 200 when the existing chat is returned. */
    @PostMapping
    public ResponseEntity<ConversationDetails> startDirectChat(@Valid @RequestBody CreateConversationRequest request,
                                                               @CurrentUserId UUID userId) {
        DirectChatResult result = conversationService.startDirectChat(request, userId);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.conversation());
    }

    @GetMapping
    public PageResponse<ConversationSummary> listConversations(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @CurrentUserId UUID userId) {
        return conversationService.listConversations(userId, page, size);
    }

    @GetMapping("/{conversationId}")
    public ConversationDetails getConversation(@PathVariable UUID conversationId, @CurrentUserId UUID userId) {
        return conversationService.getConversation(conversationId, userId);
    }
}
