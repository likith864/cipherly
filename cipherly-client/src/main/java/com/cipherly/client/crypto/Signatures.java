package com.cipherly.client.crypto;

import java.security.GeneralSecurityException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;

/** Ed25519 signatures: proof that the holder of a private key wrote exactly these bytes. */
public final class Signatures {

    public static final int SIGNATURE_BYTES = 64;

    private Signatures() {
    }

    public static byte[] sign(PrivateKey signingKey, byte[] data) {
        try {
            Signature signer = Signature.getInstance(KeyCodec.ED25519);
            signer.initSign(signingKey);
            signer.update(data);
            return signer.sign();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Signing failed", e);
        }
    }

    /** False for any bad signature, including one that isn't even the right length. */
    public static boolean verify(PublicKey signingKey, byte[] data, byte[] signature) {
        try {
            Signature verifier = Signature.getInstance(KeyCodec.ED25519);
            verifier.initVerify(signingKey);
            verifier.update(data);
            return verifier.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }
}
