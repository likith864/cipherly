package com.cipherly.client.crypto;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Set;
import java.util.UUID;

/**
 * Simplified Megolm (problem statement 9.3). Each message is encrypted with AES-GCM under its own
 * key from the hash ratchet, and signed with the session's Ed25519 key so other members can't
 * forge messages as this sender. The chat, session and index are bound in as associated data, so
 * the server can't move a message to another chat or swap its place. Learning code, not audited.
 */
public final class MegolmStyleCryptoService implements MessageCryptoService {

    /** How far ahead of a known key a message may claim to be; beyond this it's rejected, not computed. */
    private static final long MAX_SKIP = 100_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    public OutboundSession newSession(UUID conversationId) {
        byte[] chainKey = new byte[AesGcm.KEY_BYTES];
        RANDOM.nextBytes(chainKey);
        KeyPair signing = KeyCodec.newKeyPair(KeyCodec.ED25519);
        return new OutboundSession(conversationId, UUID.randomUUID().toString(), 0, chainKey,
                KeyCodec.encode(signing.getPrivate()), KeyCodec.encode(signing.getPublic()), Set.of(), false);
    }

    @Override
    public EncryptionResult encrypt(OutboundSession session, String plaintext) {
        byte[] header = header(session.conversationId(), session.sessionId(), session.index());
        byte[] ciphertext = AesGcm.encrypt(HashRatchet.messageKey(session.chainKey()), Bytes.utf8(plaintext), header);
        byte[] signature = Signatures.sign(KeyCodec.privateKey(KeyCodec.ED25519, session.signingPrivateKey()),
                Bytes.concat(header, ciphertext));
        EncryptedMessage message = new EncryptedMessage(session.sessionId(), session.index(),
                Bytes.base64(ciphertext), Bytes.base64(signature));
        return new EncryptionResult(message, session.advancedTo(HashRatchet.next(session.chainKey())));
    }

    @Override
    public String decrypt(InboundSession session, EncryptedMessage message) {
        if (!session.sessionId().equals(message.sessionId())) {
            throw invalid("The message belongs to a different session");
        }
        long steps = message.index() - session.firstIndex();
        if (steps < 0) {
            throw new DecryptionException(DecryptionException.Reason.SENT_BEFORE_YOU_HAD_THE_KEY,
                    "The key we have starts after this message");
        }
        if (steps > MAX_SKIP) {
            throw invalid("The message index is implausibly far ahead");
        }
        byte[] header = header(session.conversationId(), session.sessionId(), message.index());
        byte[] ciphertext = Bytes.fromBase64(message.ciphertext());
        if (!Signatures.verify(KeyCodec.publicKey(KeyCodec.ED25519, session.signingKey()),
                Bytes.concat(header, ciphertext), Bytes.fromBase64(message.signature()))) {
            throw invalid("The signature does not match the sender's session");
        }
        byte[] chainKey = HashRatchet.advance(session.chainKey(), steps);
        return new String(AesGcm.decrypt(HashRatchet.messageKey(chainKey), ciphertext, header), StandardCharsets.UTF_8);
    }

    private static byte[] header(UUID conversationId, String sessionId, long index) {
        return Bytes.utf8("cipherly megolm-style v1|" + conversationId + "|" + sessionId + "|" + index);
    }

    private static DecryptionException invalid(String message) {
        return new DecryptionException(DecryptionException.Reason.INVALID, message);
    }
}
