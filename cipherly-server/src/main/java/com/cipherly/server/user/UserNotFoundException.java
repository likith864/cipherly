package com.cipherly.server.user;

import com.cipherly.server.error.NotFoundException;
import java.util.UUID;

public class UserNotFoundException extends NotFoundException {

    public UserNotFoundException(UUID userId) {
        super("User not found: " + userId);
    }
}
