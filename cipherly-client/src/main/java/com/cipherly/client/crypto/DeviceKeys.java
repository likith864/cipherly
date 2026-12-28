package com.cipherly.client.crypto;

import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;

/**
 * This device's long-term keys, as Base64 text so they can be saved in the key file. Only the
 * public halves are ever uploaded.
 *
 * @param identityPrivateKey X25519: opens key shares sent to this device
 * @param signingPrivateKey  Ed25519: signs the key shares this device sends
 */
public record DeviceKeys(String identityPrivateKey, String identityPublicKey,
                         String signingPrivateKey, String signingPublicKey) {

    public static DeviceKeys generate() {
        KeyPair identity = KeyCodec.newKeyPair(KeyCodec.X25519);
        KeyPair signing = KeyCodec.newKeyPair(KeyCodec.ED25519);
        return new DeviceKeys(KeyCodec.encode(identity.getPrivate()), KeyCodec.encode(identity.getPublic()),
                KeyCodec.encode(signing.getPrivate()), KeyCodec.encode(signing.getPublic()));
    }

    PrivateKey identityPrivate() {
        return KeyCodec.privateKey(KeyCodec.X25519, identityPrivateKey);
    }

    PublicKey identityPublic() {
        return KeyCodec.publicKey(KeyCodec.X25519, identityPublicKey);
    }

    PrivateKey signingPrivate() {
        return KeyCodec.privateKey(KeyCodec.ED25519, signingPrivateKey);
    }
}
