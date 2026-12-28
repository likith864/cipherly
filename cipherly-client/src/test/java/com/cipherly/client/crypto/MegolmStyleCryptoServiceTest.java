package com.cipherly.client.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.client.crypto.DecryptionException.Reason;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MegolmStyleCryptoServiceTest {

    private final MessageCryptoService crypto = new MegolmStyleCryptoService();
    private final UUID chat = UUID.randomUUID();
    private final UUID likith = UUID.randomUUID();

    @Test
    void aMemberWithTheSessionKeyCanReadEveryMessage() {
        OutboundSession session = crypto.newSession(chat);
        InboundSession received = InboundSession.of(likith, session.keyToShare());

        EncryptionResult first = crypto.encrypt(session, "hello");
        EncryptionResult second = crypto.encrypt(first.next(), "how are you?");

        assertThat(crypto.decrypt(received, first.message())).isEqualTo("hello");
        assertThat(crypto.decrypt(received, second.message())).isEqualTo("how are you?");
    }

    @Test
    void everyMessageMovesTheRatchetOnAndGetsItsOwnIndex() {
        OutboundSession session = crypto.newSession(chat);

        EncryptionResult first = crypto.encrypt(session, "same text");
        EncryptionResult second = crypto.encrypt(first.next(), "same text");

        assertThat(first.message().index()).isZero();
        assertThat(second.message().index()).isEqualTo(1);
        assertThat(second.message().ciphertext()).isNotEqualTo(first.message().ciphertext());
        assertThat(second.next().chainKey()).isNotEqualTo(session.chainKey());
    }

    @Test
    void aKeySharedLaterCannotReadEarlierMessages() {
        OutboundSession session = crypto.newSession(chat);
        EncryptionResult before = crypto.encrypt(session, "before you joined");
        InboundSession joinedLater = InboundSession.of(likith, before.next().keyToShare());

        EncryptionResult after = crypto.encrypt(before.next(), "after you joined");

        assertThat(crypto.decrypt(joinedLater, after.message())).isEqualTo("after you joined");
        assertThatThrownBy(() -> crypto.decrypt(joinedLater, before.message()))
                .isInstanceOfSatisfying(DecryptionException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.SENT_BEFORE_YOU_HAD_THE_KEY));
    }

    @Test
    void aChangedCiphertextIsRejected() {
        OutboundSession session = crypto.newSession(chat);
        EncryptedMessage message = crypto.encrypt(session, "pay 100").message();
        byte[] ciphertext = Base64.getDecoder().decode(message.ciphertext());
        ciphertext[ciphertext.length - 1] ^= 1;
        EncryptedMessage changed = new EncryptedMessage(message.sessionId(), message.index(),
                Base64.getEncoder().encodeToString(ciphertext), message.signature());

        assertThatThrownBy(() -> crypto.decrypt(InboundSession.of(likith, session.keyToShare()), changed))
                .isInstanceOfSatisfying(DecryptionException.class, e -> assertThat(e.reason()).isEqualTo(Reason.INVALID));
    }

    @Test
    void aMessageCannotBeMovedToAnotherPlaceInTheSession() {
        OutboundSession session = crypto.newSession(chat);
        EncryptedMessage first = crypto.encrypt(session, "first").message();
        EncryptedMessage replayed = new EncryptedMessage(first.sessionId(), 1, first.ciphertext(), first.signature());

        assertThatThrownBy(() -> crypto.decrypt(InboundSession.of(likith, session.keyToShare()), replayed))
                .isInstanceOf(DecryptionException.class);
    }

    @Test
    void aMessageCannotBeReplayedIntoAnotherChat() {
        OutboundSession session = crypto.newSession(chat);
        EncryptedMessage message = crypto.encrypt(session, "for this chat only").message();
        SessionKey key = session.keyToShare();
        InboundSession sameKeysOtherChat = new InboundSession(likith, UUID.randomUUID(), key.sessionId(), key.index(),
                key.chainKey(), key.signingKey());

        assertThatThrownBy(() -> crypto.decrypt(sameKeysOtherChat, message)).isInstanceOf(DecryptionException.class);
    }

    @Test
    void anotherMemberCannotForgeMessagesInSomeoneElsesSession() {
        OutboundSession likithsSession = crypto.newSession(chat);
        InboundSession received = InboundSession.of(likith, likithsSession.keyToShare());
        // Mallory has the chain key (every member does) but not Likith's session signing key.
        OutboundSession forged = new OutboundSession(chat, likithsSession.sessionId(), 0, likithsSession.chainKey(),
                crypto.newSession(chat).signingPrivateKey(), likithsSession.signingPublicKey(),
                likithsSession.sharedWith(), false);

        EncryptedMessage fake = crypto.encrypt(forged, "I owe Mallory money").message();

        assertThatThrownBy(() -> crypto.decrypt(received, fake))
                .isInstanceOf(DecryptionException.class)
                .hasMessageContaining("signature");
    }
}
