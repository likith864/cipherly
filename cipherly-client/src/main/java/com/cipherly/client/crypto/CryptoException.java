package com.cipherly.client.crypto;

/**
 * Something went wrong in the crypto. Unchecked, and it wraps the JDK's checked exceptions, so
 * callers don't have to catch exceptions they can do nothing about (Clean Code, chapter 7).
 */
public class CryptoException extends RuntimeException {

    public CryptoException(String message) {
        super(message);
    }

    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
