package com.cipherly.server.error;

public non-sealed class ConflictException extends CipherlyException {

    public ConflictException(String message) {
        super(message);
    }
}
