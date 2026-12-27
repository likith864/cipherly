package com.cipherly.server.error;

/**
 * Base of every error the application raises on purpose. Each subclass is one category,
 * and {@link GlobalExceptionHandler} maps each category to one HTTP status.
 */
public abstract sealed class CipherlyException extends RuntimeException
        permits NotFoundException, ConflictException, ForbiddenException,
                AuthenticationFailedException, BusinessRuleException, RateLimitExceededException {

    protected CipherlyException(String message) {
        super(message);
    }
}
