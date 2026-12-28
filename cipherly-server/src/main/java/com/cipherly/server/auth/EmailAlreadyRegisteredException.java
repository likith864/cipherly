package com.cipherly.server.auth;

import com.cipherly.server.error.ConflictException;

public class EmailAlreadyRegisteredException extends ConflictException {

    public EmailAlreadyRegisteredException() {
        super("An account with this email already exists");
    }
}
