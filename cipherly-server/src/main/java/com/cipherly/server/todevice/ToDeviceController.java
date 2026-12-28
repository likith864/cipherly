package com.cipherly.server.todevice;

import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceAckRequest;
import com.cipherly.common.todevice.ToDeviceMessage;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/to-device")
public class ToDeviceController {

    private final ToDeviceService service;

    public ToDeviceController(ToDeviceService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void send(@Valid @RequestBody SendToDeviceRequest request, @CurrentUserId UUID userId) {
        service.send(userId, request);
    }

    /** Key shares that arrived while this device was offline, oldest first. */
    @GetMapping
    public List<ToDeviceMessage> pending(@CurrentUserId UUID userId) {
        return service.pending(userId);
    }

    @PostMapping("/ack")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledge(@Valid @RequestBody ToDeviceAckRequest request, @CurrentUserId UUID userId) {
        service.acknowledge(userId, request.ids());
    }
}
