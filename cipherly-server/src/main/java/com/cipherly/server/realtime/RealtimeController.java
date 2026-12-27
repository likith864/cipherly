package com.cipherly.server.realtime;

import com.cipherly.common.message.AckRequest;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.server.error.CipherlyException;
import com.cipherly.server.message.MessageService;
import com.cipherly.server.receipt.ReceiptService;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.handler.annotation.support.MethodArgumentNotValidException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

/**
 * WebSocket entry points. They call the same services as the REST controllers, so every rule
 * applies whichever way a message arrives. Errors go back to the sender on /user/queue/errors.
 */
@Controller
public class RealtimeController {

    private static final String ERRORS_QUEUE = "/queue/errors";

    private final MessageService messageService;
    private final ReceiptService receiptService;

    public RealtimeController(MessageService messageService, ReceiptService receiptService) {
        this.messageService = messageService;
        this.receiptService = receiptService;
    }

    /** The saved message reaches everyone, including the sender, through the MessageSentEvent. */
    @MessageMapping("/conversations/{conversationId}/send")
    public void send(@DestinationVariable UUID conversationId, @Valid @Payload SendMessageRequest request,
                     Principal principal) {
        messageService.send(conversationId, Principals.userIdOf(principal), request);
    }

    @MessageMapping("/messages/ack")
    public void acknowledge(@Valid @Payload AckRequest request, Principal principal) {
        receiptService.acknowledge(Principals.userIdOf(principal), request.messageIds(), request.status());
    }

    @MessageExceptionHandler(CipherlyException.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public RealtimeError handleRejected(CipherlyException exception,
                                        @Header(SimpMessageHeaderAccessor.DESTINATION_HEADER) String destination) {
        return new RealtimeError(destination, exception.getMessage());
    }

    @MessageExceptionHandler(MethodArgumentNotValidException.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public RealtimeError handleInvalid(@Header(SimpMessageHeaderAccessor.DESTINATION_HEADER) String destination) {
        return new RealtimeError(destination, "Validation failed");
    }

    @MessageExceptionHandler(DataIntegrityViolationException.class)
    @SendToUser(destinations = ERRORS_QUEUE, broadcast = false)
    public RealtimeError handleConflict(@Header(SimpMessageHeaderAccessor.DESTINATION_HEADER) String destination) {
        return new RealtimeError(destination, "The request conflicts with existing data");
    }
}
