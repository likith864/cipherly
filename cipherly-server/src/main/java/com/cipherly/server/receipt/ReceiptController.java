package com.cipherly.server.receipt;

import com.cipherly.common.message.AckRequest;
import com.cipherly.common.message.ReceiptResponse;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/messages")
public class ReceiptController {

    private final ReceiptService receiptService;

    public ReceiptController(ReceiptService receiptService) {
        this.receiptService = receiptService;
    }

    /** The same as the WebSocket destination /app/messages/ack, for clients without a live connection. */
    @PostMapping("/ack")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledge(@Valid @RequestBody AckRequest request, @CurrentUserId UUID userId) {
        receiptService.acknowledge(userId, request.messageIds(), request.status());
    }

    @GetMapping("/{messageId}/receipts")
    public List<ReceiptResponse> getReceipts(@PathVariable long messageId, @CurrentUserId UUID userId) {
        return receiptService.getReceipts(messageId, userId);
    }
}
