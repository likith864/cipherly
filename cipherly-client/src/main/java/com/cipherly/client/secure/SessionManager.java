package com.cipherly.client.secure;

import com.cipherly.client.crypto.CryptoException;
import com.cipherly.client.crypto.DecryptionException;
import com.cipherly.client.crypto.DecryptionException.Reason;
import com.cipherly.client.crypto.EncryptedMessage;
import com.cipherly.client.crypto.EncryptionResult;
import com.cipherly.client.crypto.InboundSession;
import com.cipherly.client.crypto.KeyCodec;
import com.cipherly.client.crypto.MessageCryptoService;
import com.cipherly.client.crypto.OutboundSession;
import com.cipherly.client.crypto.SecureChannelService;
import com.cipherly.client.crypto.SessionKey;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceItem;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/**
 * Decides when to share and when to rotate sessions (problem statement 9.3), and keeps every key
 * saved. Before each message it compares the chat's members with who has this session's key:
 * <ul>
 *   <li>someone new: share the session with them, at the current index, so they can't read
 *       earlier messages;</li>
 *   <li>someone gone (or a membership event said so): start a new session, which they never
 *       get. Rotating only when sending is "lazy rotation": silent members cost nothing.</li>
 * </ul>
 * Methods are synchronized because the WebSocket thread stores incoming keys while the console
 * thread sends.
 */
public final class SessionManager {

    private final UUID myId;
    private final KeyStoreContents initial;
    private final Map<UUID, OutboundSession> outbound;
    private final Map<String, InboundSession> inbound;
    private final KeyStorage storage;
    private final SecureChannelService channel;
    private final MessageCryptoService crypto;
    private final KeyServer server;
    private final JsonMapper json;

    public SessionManager(UUID myId, KeyStoreContents contents, KeyStorage storage, SecureChannelService channel,
                          MessageCryptoService crypto, KeyServer server, JsonMapper json) {
        this.myId = myId;
        this.initial = contents;
        this.outbound = new HashMap<>(contents.outbound());
        this.inbound = new HashMap<>(contents.inbound());
        this.storage = storage;
        this.channel = channel;
        this.crypto = crypto;
        this.server = server;
        this.json = json;
    }

    /** Shares or rotates the session as needed, then encrypts {@code text} once for everyone. */
    public synchronized EncryptedMessage encrypt(UUID conversationId, Collection<UUID> memberIds, String text) {
        Set<UUID> others = new HashSet<>(memberIds);
        others.remove(myId);

        OutboundSession session = outbound.get(conversationId);
        if (session == null || session.needsRotation() || !others.containsAll(session.sharedWith())) {
            session = crypto.newSession(conversationId);
            // A copy for ourselves, so we can read our own messages when they come back.
            inbound.put(session.sessionId(), InboundSession.of(myId, session.keyToShare()));
        }
        Set<UUID> missing = new HashSet<>(others);
        missing.removeAll(session.sharedWith());
        if (!missing.isEmpty()) {
            session = session.sharedAlsoWith(share(session.keyToShare(), missing));
        }

        EncryptionResult result = crypto.encrypt(session, text);
        outbound.put(conversationId, result.next());
        save(); // before sending, so a crash can never make us reuse a message key
        return result.message();
    }

    /** @throws DecryptionException with the reason it can't be shown */
    public synchronized String decrypt(MessageResponse message) {
        InboundSession session = inbound.get(message.sessionId());
        if (session == null) {
            throw new DecryptionException(Reason.NO_KEY_YET, "No key yet for session " + message.sessionId());
        }
        // The key must have come from this sender, for this chat; otherwise the server moved or forged it.
        if (!session.senderId().equals(message.senderId()) || !session.conversationId().equals(message.conversationId())) {
            throw new DecryptionException(Reason.INVALID, "The message does not match its session");
        }
        return crypto.decrypt(session, new EncryptedMessage(message.sessionId(), message.messageIndex(),
                message.ciphertext(), message.signature()));
    }

    /**
     * Checks a key share came from its sender and stores the session key in it.
     *
     * @return the chat the key is for
     * @throws CryptoException if it isn't a genuine share from that sender for that chat
     */
    public synchronized UUID acceptKeyShare(ToDeviceMessage share) {
        UserKeysResponse sender = server.keysOf(share.senderId())
                .orElseThrow(() -> new CryptoException("The sender of a key share has no published keys"));
        byte[] plaintext = channel.open(share.ciphertext(), KeyCodec.publicKey(KeyCodec.ED25519, sender.signingKey()));
        SessionKey key = json.readValue(plaintext, SessionKey.class);
        if (!key.conversationId().equals(share.conversationId())) {
            throw new CryptoException("The key share is for a different chat than it claims");
        }
        InboundSession existing = inbound.get(key.sessionId());
        if (existing != null && !existing.senderId().equals(share.senderId())) {
            throw new CryptoException("Someone else's session id was reused");
        }
        // Keep whichever copy starts earlier: it can decrypt more.
        if (existing == null || key.index() < existing.firstIndex()) {
            inbound.put(key.sessionId(), InboundSession.of(share.senderId(), key));
            save();
        }
        return key.conversationId();
    }

    /** People left a group: our next message there starts a new session. If we left, there is nothing to send to. */
    public synchronized void membersLeft(UUID conversationId, Collection<UUID> userIds) {
        if (userIds.contains(myId)) {
            outbound.remove(conversationId);
        } else {
            outbound.computeIfPresent(conversationId, (id, session) -> session.markedForRotation());
        }
        save();
    }

    /** Seals the session key for each member; members who haven't set up encryption yet are skipped. */
    private List<UUID> share(SessionKey key, Set<UUID> recipients) {
        byte[] plaintext = json.writeValueAsBytes(key);
        List<ToDeviceItem> items = new ArrayList<>();
        List<UUID> reached = new ArrayList<>();
        for (UUID recipient : recipients) {
            Optional<UserKeysResponse> keys = server.keysOf(recipient);
            if (keys.isEmpty()) {
                continue; // they'll get it on a later message, once they have keys
            }
            items.add(new ToDeviceItem(recipient,
                    channel.seal(plaintext, KeyCodec.publicKey(KeyCodec.X25519, keys.get().identityKey()))));
            reached.add(recipient);
        }
        if (!items.isEmpty()) {
            server.sendKeyShares(new SendToDeviceRequest(key.conversationId(), items));
        }
        return reached;
    }

    private void save() {
        storage.save(new KeyStoreContents(initial.device(), outbound, inbound));
    }
}
