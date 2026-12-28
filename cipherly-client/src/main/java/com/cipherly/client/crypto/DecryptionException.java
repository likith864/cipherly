package com.cipherly.client.crypto;

/** A message that can't be shown, and why, so the screen can say something useful instead. */
public class DecryptionException extends CryptoException {

    public enum Reason {
        /** We don't have the sender's session key, at least not yet. */
        NO_KEY_YET,
        /** We got the key from a later point on, such as after joining a group. */
        SENT_BEFORE_YOU_HAD_THE_KEY,
        /** The ciphertext or its signature doesn't check out: changed, forged or corrupt. */
        INVALID
    }

    private final Reason reason;

    public DecryptionException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
