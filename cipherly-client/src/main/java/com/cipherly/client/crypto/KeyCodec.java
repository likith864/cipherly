package com.cipherly.client.crypto;

import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Turns X25519 and Ed25519 keys into Base64 text and back, using the standard encodings (X.509
 * for public keys, PKCS#8 for private ones). The server's key directory checks the same format.
 */
public final class KeyCodec {

    public static final String X25519 = "X25519";
    public static final String ED25519 = "Ed25519";

    private KeyCodec() {
    }

    public static KeyPair newKeyPair(String algorithm) {
        try {
            return KeyPairGenerator.getInstance(algorithm).generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("This Java has no " + algorithm, e);
        }
    }

    public static String encode(Key key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    public static PublicKey publicKey(String algorithm, String base64) {
        try {
            return KeyFactory.getInstance(algorithm).generatePublic(new X509EncodedKeySpec(Bytes.fromBase64(base64)));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Not a valid " + algorithm + " public key", e);
        }
    }

    public static PrivateKey privateKey(String algorithm, String base64) {
        try {
            return KeyFactory.getInstance(algorithm).generatePrivate(new PKCS8EncodedKeySpec(Bytes.fromBase64(base64)));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Not a valid " + algorithm + " private key", e);
        }
    }
}
