package com.cipherly.server.group;

import com.cipherly.server.error.ForbiddenException;

public class NotGroupAdminException extends ForbiddenException {

    public NotGroupAdminException() {
        super("Only group admins can do this");
    }
}
