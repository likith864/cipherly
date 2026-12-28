package com.cipherly.client.crypto;

import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.HKDFBytesGenerator;
import org.bouncycastle.crypto.params.HKDFParameters;

/**
 * HKDF with SHA-256 (RFC 5869): turns a shared secret, such as the result of an X25519 key
 * agreement, into a proper key. Java 21 has no HKDF, so Bouncy Castle does the work. This is the
 * only class that knows that, so swapping it out later (for Java 25's own KDF API, say) touches
 * nothing else (Clean Code, chapter 8: boundaries).
 */
public final class Hkdf {

    private Hkdf() {
    }

    /**
     * @param inputKeyMaterial the secret to stretch
     * @param salt             optional randomness or context; may be empty
     * @param info             what the key is for, so keys for different purposes never match
     */
    public static byte[] deriveKey(byte[] inputKeyMaterial, byte[] salt, byte[] info, int length) {
        HKDFBytesGenerator generator = new HKDFBytesGenerator(new SHA256Digest());
        generator.init(new HKDFParameters(inputKeyMaterial, salt, info));
        byte[] key = new byte[length];
        generator.generateBytes(key, 0, length);
        return key;
    }
}
