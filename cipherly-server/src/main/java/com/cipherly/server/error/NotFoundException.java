package com.cipherly.server.error;

public non-sealed class NotFoundException extends CipherlyException {

    public NotFoundException(String message) {
        super(message);
    }
}
