package com.cipherly.client.crypto;

import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.Arrays;
import javax.crypto.KeyAgreement;

/**
 * Simplified Olm (problem statement 9.2). For each share:
 * <ol>
 *   <li>make a throwaway (ephemeral) X25519 key pair;</li>
 *   <li>combine its private key with the recipient's identity key (X25519): both sides arrive at
 *       the same secret, which nobody watching the traffic can work out;</li>
 *   <li>turn that secret into an AES key with HKDF;</li>
 *   <li>encrypt with AES-GCM, and sign everything with this device's Ed25519 key.</li>
 * </ol>
 * Layout: version (1) | ephemeral public key (44) | nonce + ciphertext + tag | signature (64).
 * Unlike real Olm there are no one-time keys or double ratchet: if a recipient's identity key ever
 * leaked, every share sent to it could be read. Learning code, not audited.
 */
public final class OlmStyleChannelService implements SecureChannelService {

    private static final byte VERSION = 1;
    private static final int PUBLIC_KEY_BYTES = 44; // X.509 encoding of an X25519 key
    private static final byte[] INFO = Bytes.utf8("cipherly olm-style key share v1");

    private final DeviceKeys own;

    public OlmStyleChannelService(DeviceKeys own) {
        this.own = own;
    }

    @Override
    public String seal(byte[] plaintext, PublicKey recipientIdentityKey) {
        KeyPair ephemeral = KeyCodec.newKeyPair(KeyCodec.X25519);
        byte[] ephemeralKey = ephemeral.getPublic().getEncoded();
        byte[] context = context(ephemeralKey, recipientIdentityKey.getEncoded());
        byte[] key = Hkdf.deriveKey(agree(ephemeral.getPrivate(), recipientIdentityKey), context, INFO,
                AesGcm.KEY_BYTES);

        byte[] signed = Bytes.concat(new byte[] {VERSION}, ephemeralKey, AesGcm.encrypt(key, plaintext, context));
        // The recipient's key is signed too, so a share can't be passed off as meant for someone else.
        byte[] signature = Signatures.sign(own.signingPrivate(), Bytes.concat(signed, recipientIdentityKey.getEncoded()));
        return Bytes.base64(Bytes.concat(signed, signature));
    }

    @Override
    public byte[] open(String sealed, PublicKey senderSigningKey) {
        byte[] bytes = Bytes.fromBase64(sealed);
        int signatureStart = bytes.length - Signatures.SIGNATURE_BYTES;
        if (signatureStart < 1 + PUBLIC_KEY_BYTES || bytes[0] != VERSION) {
            throw invalid("Not a key share this client understands");
        }
        byte[] signed = Arrays.copyOfRange(bytes, 0, signatureStart);
        byte[] signature = Arrays.copyOfRange(bytes, signatureStart, bytes.length);
        byte[] myIdentityKey = own.identityPublic().getEncoded();
        if (!Signatures.verify(senderSigningKey, Bytes.concat(signed, myIdentityKey), signature)) {
            throw invalid("The key share is not signed by its sender, or is not for this device");
        }

        byte[] ephemeralKey = Arrays.copyOfRange(signed, 1, 1 + PUBLIC_KEY_BYTES);
        byte[] context = context(ephemeralKey, myIdentityKey);
        byte[] key = Hkdf.deriveKey(agree(own.identityPrivate(), KeyCodec.publicKey(KeyCodec.X25519,
                Bytes.base64(ephemeralKey))), context, INFO, AesGcm.KEY_BYTES);
        return AesGcm.decrypt(key, Arrays.copyOfRange(signed, 1 + PUBLIC_KEY_BYTES, signed.length), context);
    }

    /** Binds the derived key and the ciphertext to this exact pair of keys. */
    private static byte[] context(byte[] ephemeralKey, byte[] recipientIdentityKey) {
        return Bytes.concat(new byte[] {VERSION}, ephemeralKey, recipientIdentityKey);
    }

    private static byte[] agree(PrivateKey privateKey, PublicKey publicKey) {
        try {
            KeyAgreement agreement = KeyAgreement.getInstance(KeyCodec.X25519);
            agreement.init(privateKey);
            agreement.doPhase(publicKey, true);
            return agreement.generateSecret();
        } catch (GeneralSecurityException e) {
            throw invalid("X25519 key agreement failed");
        }
    }

    private static DecryptionException invalid(String message) {
        return new DecryptionException(DecryptionException.Reason.INVALID, message);
    }
}
