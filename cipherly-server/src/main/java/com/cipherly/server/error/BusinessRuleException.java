package com.cipherly.server.error;

/** The request is well-formed but breaks a business rule, such as removing the last admin. */
public non-sealed class BusinessRuleException extends CipherlyException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
