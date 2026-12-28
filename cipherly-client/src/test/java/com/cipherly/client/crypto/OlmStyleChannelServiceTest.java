package com.cipherly.client.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.PublicKey;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class OlmStyleChannelServiceTest {

    private final DeviceKeys likith = DeviceKeys.generate();
    private final DeviceKeys rahul = DeviceKeys.generate();
    private final DeviceKeys mallory = DeviceKeys.generate();

    private final byte[] sessionKey = "the session key".getBytes(StandardCharsets.UTF_8);

    @Test
    void theRecipientCanOpenAShareAndGetsBackExactlyWhatWasSealed() {
        String sealed = channelOf(likith).seal(sessionKey, identityOf(rahul));

        assertThat(channelOf(rahul).open(sealed, signingKeyOf(likith))).isEqualTo(sessionKey);
    }

    @Test
    void sealingTheSameKeyTwiceGivesDifferentCiphertext() {
        // A fresh throwaway key each time, so two shares can't even be matched up.
        assertThat(channelOf(likith).seal(sessionKey, identityOf(rahul)))
                .isNotEqualTo(channelOf(likith).seal(sessionKey, identityOf(rahul)));
    }

    @Test
    void nobodyElseCanOpenIt() {
        String sealed = channelOf(likith).seal(sessionKey, identityOf(rahul));

        assertThatThrownBy(() -> channelOf(mallory).open(sealed, signingKeyOf(likith)))
                .isInstanceOf(DecryptionException.class);
    }

    @Test
    void aShareSignedBySomeoneOtherThanTheClaimedSenderIsRejected() {
        String sealedByMallory = channelOf(mallory).seal(sessionKey, identityOf(rahul));

        assertThatThrownBy(() -> channelOf(rahul).open(sealedByMallory, signingKeyOf(likith)))
                .isInstanceOf(DecryptionException.class)
                .hasMessageContaining("not signed by its sender");
    }

    @Test
    void changingAnyByteIsDetected() {
        byte[] sealed = Base64.getDecoder().decode(channelOf(likith).seal(sessionKey, identityOf(rahul)));
        sealed[60] ^= 1; // somewhere in the ciphertext

        assertThatThrownBy(() -> channelOf(rahul).open(Base64.getEncoder().encodeToString(sealed), signingKeyOf(likith)))
                .isInstanceOf(DecryptionException.class);
    }

    private static SecureChannelService channelOf(DeviceKeys device) {
        return new OlmStyleChannelService(device);
    }

    private static PublicKey identityOf(DeviceKeys device) {
        return KeyCodec.publicKey(KeyCodec.X25519, device.identityPublicKey());
    }

    private static PublicKey signingKeyOf(DeviceKeys device) {
        return KeyCodec.publicKey(KeyCodec.ED25519, device.signingPublicKey());
    }
}
