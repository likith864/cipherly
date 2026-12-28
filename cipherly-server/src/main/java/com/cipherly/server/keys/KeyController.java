package com.cipherly.server.keys;

import com.cipherly.common.keys.PublishKeysRequest;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/keys")
public class KeyController {

    private final KeyService keyService;

    public KeyController(KeyService keyService) {
        this.keyService = keyService;
    }

    @PutMapping("/me")
    public UserKeysResponse publish(@Valid @RequestBody PublishKeysRequest request, @CurrentUserId UUID userId) {
        return keyService.publish(userId, request);
    }

    @GetMapping("/{userId}")
    public UserKeysResponse keysOf(@PathVariable UUID userId) {
        return keyService.keysOf(userId);
    }
}
