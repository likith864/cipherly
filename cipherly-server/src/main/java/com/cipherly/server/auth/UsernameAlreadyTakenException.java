package com.cipherly.server.auth;

import com.cipherly.server.error.ConflictException;

public class UsernameAlreadyTakenException extends ConflictException {

    public UsernameAlreadyTakenException(String username) {
        super("Username is already taken: " + username);
    }
}
