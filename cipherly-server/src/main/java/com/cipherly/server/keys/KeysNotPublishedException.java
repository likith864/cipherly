package com.cipherly.server.keys;

import com.cipherly.server.error.NotFoundException;
import java.util.UUID;

public class KeysNotPublishedException extends NotFoundException {

    public KeysNotPublishedException(UUID userId) {
        super("This user has not set up encryption yet: " + userId);
    }
}
