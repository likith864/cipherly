package com.cipherly.server.error;

public non-sealed class AuthenticationFailedException extends CipherlyException {

    public AuthenticationFailedException(String message) {
        super(message);
    }
}
