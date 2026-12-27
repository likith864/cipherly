package com.cipherly.server.security;

import java.time.Duration;

/** A signed JWT and how long it is valid. */
public record AccessToken(String value, Duration validFor) {
}
