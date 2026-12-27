package com.cipherly.server.auth;

import com.cipherly.server.error.AuthenticationFailedException;

/** Deliberately vague, so the message never reveals whether the email exists. */
public class InvalidCredentialsException extends AuthenticationFailedException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
