package com.cipherly.server.error;

public non-sealed class RateLimitExceededException extends CipherlyException {

    public RateLimitExceededException(String message) {
        super(message);
    }
}
