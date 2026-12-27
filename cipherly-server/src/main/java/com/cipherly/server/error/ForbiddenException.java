package com.cipherly.server.error;

public non-sealed class ForbiddenException extends CipherlyException {

    public ForbiddenException(String message) {
        super(message);
    }
}
