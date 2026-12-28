package com.cipherly.client.crypto;

import java.security.GeneralSecurityException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The Megolm-style hash ratchet. A session has a chain key for each message index; HMAC-SHA256 of
 * it makes that message's key, and a second HMAC makes the next chain key. HMAC can't be reversed,
 * so a chain key reveals later messages but never earlier ones: the ratchet only moves forward.
 */
final class HashRatchet {

    private static final byte[] MESSAGE_KEY = {0x01};
    private static final byte[] NEXT_CHAIN_KEY = {0x02};

    private HashRatchet() {
    }

    static byte[] messageKey(byte[] chainKey) {
        return hmac(chainKey, MESSAGE_KEY);
    }

    static byte[] next(byte[] chainKey) {
        return hmac(chainKey, NEXT_CHAIN_KEY);
    }

    static byte[] advance(byte[] chainKey, long steps) {
        byte[] key = chainKey;
        for (long step = 0; step < steps; step++) {
            key = next(key);
        }
        return key;
    }

    private static byte[] hmac(byte[] key, byte[] data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new CryptoException("HMAC-SHA256 failed", e);
        }
    }
}
