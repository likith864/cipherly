package com.cipherly.client.secure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.client.crypto.CryptoException;
import com.cipherly.client.crypto.DecryptionException;
import com.cipherly.client.crypto.DecryptionException.Reason;
import com.cipherly.client.crypto.DeviceKeys;
import com.cipherly.client.crypto.EncryptedMessage;
import com.cipherly.client.crypto.MegolmStyleCryptoService;
import com.cipherly.client.crypto.OlmStyleChannelService;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * Several people's devices talking through a fake server, to check the promises of problem
 * statement 9: members can read, removed members can't, new members can't read history.
 */
class SessionManagerTest {

    private final FakeServer server = new FakeServer();
    private final UUID group = UUID.randomUUID();
    private final Device likith = new Device("likith");
    private final Device rahul = new Device("rahul");
    private final Device asha = new Device("asha");

    @Test
    void everyMemberCanReadAMessageAndSoCanTheSender() {
        EncryptedMessage message = likith.send(group, "hello team", likith, rahul, asha);
        server.deliverAll();

        assertThat(rahul.read(group, likith, message)).isEqualTo("hello team");
        assertThat(asha.read(group, likith, message)).isEqualTo("hello team");
        assertThat(likith.read(group, likith, message)).isEqualTo("hello team");
    }

    @Test
    void theKeyIsSharedOnceThenEachMessageCostsNothingExtra() {
        likith.send(group, "one", likith, rahul, asha);
        likith.send(group, "two", likith, rahul, asha);
        likith.send(group, "three", likith, rahul, asha);

        assertThat(server.sharesSent).isEqualTo(2); // one each for Rahul and Asha, then none
    }

    @Test
    void aRemovedMemberCannotReadAnythingSentAfterwards() {
        likith.send(group, "before", likith, rahul, asha);
        server.deliverAll();

        likith.manager.membersLeft(group, List.of(asha.id)); // the membership event
        EncryptedMessage after = likith.send(group, "after asha left", likith, rahul);
        server.deliverAll();

        assertThat(rahul.read(group, likith, after)).isEqualTo("after asha left");
        assertThatThrownBy(() -> asha.read(group, likith, after))
                .isInstanceOfSatisfying(DecryptionException.class, e -> assertThat(e.reason()).isEqualTo(Reason.NO_KEY_YET));
    }

    @Test
    void theSessionRotatesEvenIfTheMembershipEventWasMissed() {
        EncryptedMessage before = likith.send(group, "before", likith, rahul, asha);
        server.deliverAll();

        // No membersLeft call: the member list alone shows Asha is gone.
        EncryptedMessage after = likith.send(group, "after", likith, rahul);

        assertThat(after.sessionId()).isNotEqualTo(before.sessionId());
    }

    @Test
    void someoneWhoJoinsCanReadFromThenOnButNotEarlierMessages() {
        Device dev = new Device("dev");
        EncryptedMessage beforeJoining = likith.send(group, "before dev joined", likith, rahul);
        EncryptedMessage afterJoining = likith.send(group, "welcome dev", likith, rahul, dev);
        server.deliverAll();

        assertThat(dev.read(group, likith, afterJoining)).isEqualTo("welcome dev");
        assertThatThrownBy(() -> dev.read(group, likith, beforeJoining))
                .isInstanceOfSatisfying(DecryptionException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.SENT_BEFORE_YOU_HAD_THE_KEY));
    }

    @Test
    void aMemberWithoutKeysYetIsSkippedThenGetsTheKeyOnceTheyHaveSome() {
        Device newcomer = new Device("newcomer", false);
        likith.send(group, "first", likith, newcomer);
        assertThat(server.sharesSent).isZero();

        server.publish(newcomer);
        EncryptedMessage second = likith.send(group, "second", likith, newcomer);
        server.deliverAll();

        assertThat(newcomer.read(group, likith, second)).isEqualTo("second");
    }

    @Test
    void aKeyShareForgedInSomeoneElsesNameIsRejected() {
        Device mallory = new Device("mallory");
        mallory.send(group, "hi", mallory, rahul);
        ToDeviceMessage share = server.inboxOf(rahul).getFirst();
        ToDeviceMessage claimedToBeFromLikith = new ToDeviceMessage(share.id(), likith.id, share.conversationId(),
                share.ciphertext(), share.createdAt());

        assertThatThrownBy(() -> rahul.manager.acceptKeyShare(claimedToBeFromLikith))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void aMessageClaimedToBeFromSomeoneElseIsRejected() {
        EncryptedMessage fromLikith = likith.send(group, "hello", likith, rahul);
        server.deliverAll();

        assertThatThrownBy(() -> rahul.read(group, asha, fromLikith))
                .isInstanceOfSatisfying(DecryptionException.class, e -> assertThat(e.reason()).isEqualTo(Reason.INVALID));
    }

    @Test
    void afterARestartTheSavedKeysStillReadOldMessagesAndTheRatchetCarriesOn() {
        EncryptedMessage first = likith.send(group, "first", likith, rahul);
        server.deliverAll();
        rahul.restart();
        likith.restart();

        EncryptedMessage second = likith.send(group, "second", likith, rahul);
        server.deliverAll();

        assertThat(rahul.read(group, likith, first)).isEqualTo("first");
        assertThat(rahul.read(group, likith, second)).isEqualTo("second");
        assertThat(second.sessionId()).isEqualTo(first.sessionId());
        assertThat(second.index()).isEqualTo(first.index() + 1);
    }

    /** One person's device: keys, saved state and a session manager. */
    private final class Device {

        final UUID id = UUID.randomUUID();
        final DeviceKeys keys = DeviceKeys.generate();
        KeyStoreContents saved = KeyStoreContents.fresh(keys);
        SessionManager manager;

        Device(String name) {
            this(name, true);
        }

        Device(String name, boolean publishKeys) {
            if (publishKeys) {
                server.publish(this);
            }
            server.devices.put(id, this);
            restart();
        }

        void restart() {
            manager = new SessionManager(id, saved, contents -> saved = contents, new OlmStyleChannelService(keys),
                    new MegolmStyleCryptoService(), server.as(id), JsonMapper.builder().build());
        }

        EncryptedMessage send(UUID chat, String text, Device... members) {
            return manager.encrypt(chat, List.of(members).stream().map(member -> member.id).toList(), text);
        }

        String read(UUID chat, Device claimedSender, EncryptedMessage message) {
            return manager.decrypt(new MessageResponse(1, 1, chat, "client-id", claimedSender.id, "someone",
                    MessageType.ENCRYPTED, null, null, null, Instant.now(), message.ciphertext(), message.sessionId(),
                    message.index(), message.signature()));
        }
    }

    /** Stores public keys and queues key shares, like the real server; the shares stay opaque to it. */
    private static final class FakeServer {

        final Map<UUID, UserKeysResponse> keys = new HashMap<>();
        final Map<UUID, Device> devices = new HashMap<>();
        final Map<UUID, List<ToDeviceMessage>> queues = new HashMap<>();
        final AtomicLong ids = new AtomicLong();
        int sharesSent;

        void publish(Device device) {
            keys.put(device.id, new UserKeysResponse(device.id, device.keys.identityPublicKey(),
                    device.keys.signingPublicKey()));
        }

        /** The server as one device sees it: like the real one, it knows the sender from the login. */
        KeyServer as(UUID sender) {
            return new KeyServer() {
                @Override
                public Optional<UserKeysResponse> keysOf(UUID userId) {
                    return Optional.ofNullable(keys.get(userId));
                }

                @Override
                public void sendKeyShares(SendToDeviceRequest request) {
                    request.messages().forEach(item -> {
                        sharesSent++;
                        inboxOf(item.recipientId()).add(new ToDeviceMessage(ids.incrementAndGet(), sender,
                                request.conversationId(), item.ciphertext(), Instant.now()));
                    });
                }
            };
        }

        List<ToDeviceMessage> inboxOf(Device device) {
            return inboxOf(device.id);
        }

        void deliverAll() {
            queues.forEach((recipient, shares) -> {
                shares.forEach(share -> devices.get(recipient).manager.acceptKeyShare(share));
                shares.clear();
            });
        }

        private List<ToDeviceMessage> inboxOf(UUID userId) {
            return queues.computeIfAbsent(userId, id -> new ArrayList<>());
        }
    }
}
