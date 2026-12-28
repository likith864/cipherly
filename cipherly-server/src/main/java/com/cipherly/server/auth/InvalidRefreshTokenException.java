package com.cipherly.server.auth;

import com.cipherly.server.error.AuthenticationFailedException;

/** Unknown, expired, revoked or reused. The same message for all, so it reveals nothing. */
public class InvalidRefreshTokenException extends AuthenticationFailedException {

    public InvalidRefreshTokenException() {
        super("Your session has expired. Log in again");
    }
}
