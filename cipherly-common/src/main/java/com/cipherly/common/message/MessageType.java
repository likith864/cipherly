package com.cipherly.common.message;

public enum MessageType {
    /** A normal message typed by a user. */
    TEXT,
    /** Written by the server, such as "Rahul joined the group". Clients cannot send these. */
    SYSTEM,
    /** Ciphertext from a secure chat; the server cannot read it. */
    ENCRYPTED
}
