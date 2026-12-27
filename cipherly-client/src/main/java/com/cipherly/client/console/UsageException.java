package com.cipherly.client.console;

/** The user typed a command wrongly, or at the wrong time. The message says what to do instead. */
public class UsageException extends RuntimeException {

    public UsageException(String message) {
        super(message);
    }
}
