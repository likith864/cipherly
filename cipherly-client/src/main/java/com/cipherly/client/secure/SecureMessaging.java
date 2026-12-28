package com.cipherly.client.secure;

import com.cipherly.client.api.KeysApi;
import com.cipherly.client.api.ToDeviceApi;
import com.cipherly.client.crypto.CryptoException;
import com.cipherly.client.crypto.DecryptionException;
import com.cipherly.client.crypto.DeviceKeys;
import com.cipherly.client.crypto.EncryptedMessage;
import com.cipherly.client.crypto.MegolmStyleCryptoService;
import com.cipherly.client.crypto.OlmStyleChannelService;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.keys.PublishKeysRequest;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import tools.jackson.databind.json.JsonMapper;

/**
 * The one place the console goes for end-to-end encryption: unlock at login, {@link #prepare}
 * before sending, {@link #reveal} when a message arrives. The rest of the console only ever sees
 * plain text, and plain chats pass straight through.
 */
public final class SecureMessaging {

    private final KeysApi keysApi;
    private final ToDeviceApi toDeviceApi;
    private final JsonMapper json;
    private final Path keyDirectory;
    private final int pbkdf2Iterations;
    /** Chats showing a message whose key hadn't arrived; when it does, the user is told. */
    private final Set<UUID> waitingForKeys = ConcurrentHashMap.newKeySet();
    private volatile SessionManager manager;

    public SecureMessaging(KeysApi keysApi, ToDeviceApi toDeviceApi, JsonMapper json, Path keyDirectory,
                           int pbkdf2Iterations) {
        this.keysApi = keysApi;
        this.toDeviceApi = toDeviceApi;
        this.json = json;
        this.keyDirectory = keyDirectory;
        this.pbkdf2Iterations = pbkdf2Iterations;
    }

    /**
     * Opens this user's key file with their password, or makes their keys the first time, and
     * makes sure the server has the public halves.
     */
    public void unlock(UUID myId, String password) {
        KeyFile file = KeyFile.unlock(keyDirectory.resolve(myId + ".keys"), password, pbkdf2Iterations, json);
        KeyStoreContents contents = file.contents().orElseGet(() -> {
            KeyStoreContents fresh = KeyStoreContents.fresh(DeviceKeys.generate());
            file.save(fresh);
            return fresh;
        });
        publishIfChanged(myId, contents.device());
        manager = new SessionManager(myId, contents, file, new OlmStyleChannelService(contents.device()),
                new MegolmStyleCryptoService(), new ServerKeys(), json);
    }

    /** Forgets the keys in memory; the file stays, locked by the password. */
    public void lock() {
        manager = null;
        waitingForKeys.clear();
    }

    /** A TEXT request for a plain chat; for a secure one, the text encrypted, sharing keys first if needed. */
    public SendMessageRequest prepare(ConversationDetails chat, String text, Long replyToMessageId) {
        String clientMessageId = UUID.randomUUID().toString();
        if (!isSecure(chat.type())) {
            return new SendMessageRequest(clientMessageId, MessageType.TEXT, text, replyToMessageId);
        }
        List<UUID> memberIds = chat.members().stream().map(MemberDetails::userId).toList();
        EncryptedMessage encrypted = requireUnlocked().encrypt(chat.id(), memberIds, text);
        return SendMessageRequest.encrypted(clientMessageId, replyToMessageId, encrypted.ciphertext(),
                encrypted.sessionId(), encrypted.index(), encrypted.signature());
    }

    /** The message with its text decrypted, or a short note saying why it can't be shown. */
    public MessageResponse reveal(MessageResponse message) {
        if (message.type() != MessageType.ENCRYPTED) {
            return message;
        }
        SessionManager current = manager;
        if (current == null) {
            return message.withContent("[encrypted]");
        }
        try {
            return message.withContent(current.decrypt(message));
        } catch (DecryptionException e) {
            if (e.reason() == DecryptionException.Reason.NO_KEY_YET) {
                waitingForKeys.add(message.conversationId());
            }
            return message.withContent(placeholder(e.reason()));
        }
    }

    /**
     * Stores a key share pushed live, then tells the server it's safe here.
     *
     * @return the chat, if it had messages waiting for this key
     */
    public Optional<UUID> acceptKeyShare(ToDeviceMessage share) {
        Optional<UUID> unlocked = accept(share);
        toDeviceApi.acknowledge(List.of(share.id()));
        return unlocked;
    }

    /**
     * Collects key shares that arrived while offline. Call before fetching missed messages, so
     * their keys are already here.
     *
     * @return chats that had messages waiting for these keys
     */
    public Set<UUID> collectPendingKeyShares() {
        List<ToDeviceMessage> pending = toDeviceApi.pending();
        Set<UUID> unlocked = new HashSet<>();
        pending.forEach(share -> accept(share).ifPresent(unlocked::add));
        if (!pending.isEmpty()) {
            toDeviceApi.acknowledge(pending.stream().map(ToDeviceMessage::id).toList());
        }
        return unlocked;
    }

    public void membersLeft(UUID conversationId, List<UUID> userIds) {
        SessionManager current = manager;
        if (current != null) {
            current.membersLeft(conversationId, userIds);
        }
    }

    public static boolean isSecure(ConversationType type) {
        return type == ConversationType.SECURE_DIRECT || type == ConversationType.SECURE_GROUP;
    }

    /** A share that isn't genuine is dropped (and still acknowledged: it will never become valid). */
    private Optional<UUID> accept(ToDeviceMessage share) {
        try {
            UUID chat = requireUnlocked().acceptKeyShare(share);
            return waitingForKeys.remove(chat) ? Optional.of(chat) : Optional.empty();
        } catch (CryptoException e) {
            return Optional.empty();
        }
    }

    private void publishIfChanged(UUID myId, DeviceKeys device) {
        Optional<UserKeysResponse> published = keysApi.keysOf(myId);
        boolean current = published.isPresent()
                && published.get().identityKey().equals(device.identityPublicKey())
                && published.get().signingKey().equals(device.signingPublicKey());
        if (!current) {
            keysApi.publish(new PublishKeysRequest(device.identityPublicKey(), device.signingPublicKey()));
        }
    }

    private SessionManager requireUnlocked() {
        SessionManager current = manager;
        if (current == null) {
            throw new CryptoException("Log in first: your encryption keys are locked");
        }
        return current;
    }

    private static String placeholder(DecryptionException.Reason reason) {
        return switch (reason) {
            case NO_KEY_YET -> "[waiting for the key to this message]";
            case SENT_BEFORE_YOU_HAD_THE_KEY -> "[sent before you had the key]";
            case INVALID -> "[could not be decrypted]";
        };
    }

    /** The real server, behind the small interface {@link SessionManager} needs. */
    private final class ServerKeys implements KeyServer {

        @Override
        public Optional<UserKeysResponse> keysOf(UUID userId) {
            return keysApi.keysOf(userId);
        }

        @Override
        public void sendKeyShares(SendToDeviceRequest request) {
            toDeviceApi.send(request);
        }
    }
}
