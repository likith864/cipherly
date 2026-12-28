package com.cipherly.server.conversation;

import com.cipherly.common.conversation.ConversationType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "conversations")
public class Conversation {

    private static final String SECURE_DIRECT_KEY_PREFIX = "s:";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ConversationType type;

    @Column(length = 100)
    private String name;

    @Column(name = "only_admins_can_post", nullable = false)
    private boolean onlyAdminsCanPost;

    @Column(name = "direct_key", length = 80, unique = true)
    private String directKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;

    /** How many messages have been numbered in this chat; the next one gets this plus one. */
    @Column(name = "message_count", nullable = false)
    private long messageCount;

    protected Conversation() {
    }

    private Conversation(ConversationType type, String name, String directKey, Instant now) {
        this.type = type;
        this.name = name;
        this.directKey = directKey;
        this.createdAt = now;
        this.lastActivityAt = now;
    }

    /** @param type DIRECT or SECURE_DIRECT */
    public static Conversation direct(ConversationType type, UUID firstUserId, UUID secondUserId, Instant now) {
        return new Conversation(type, null, directKeyOf(type, firstUserId, secondUserId), now);
    }

    /** @param type GROUP or SECURE_GROUP */
    public static Conversation group(ConversationType type, String name, Instant now) {
        return new Conversation(type, name, null, now);
    }

    /**
     * The same two users always give the same key, whichever of them starts the chat. A secure
     * chat gets its own key, so two people can have one plain and one secure chat.
     */
    public static String directKeyOf(ConversationType type, UUID firstUserId, UUID secondUserId) {
        String pair = Stream.of(firstUserId.toString(), secondUserId.toString())
                .sorted()
                .reduce((first, second) -> first + ":" + second)
                .orElseThrow();
        return type == ConversationType.SECURE_DIRECT ? SECURE_DIRECT_KEY_PREFIX + pair : pair;
    }

    public boolean isGroup() {
        return type == ConversationType.GROUP || type == ConversationType.SECURE_GROUP;
    }

    /** End-to-end encrypted: the server only ever sees ciphertext here. */
    public boolean isSecure() {
        return type == ConversationType.SECURE_DIRECT || type == ConversationType.SECURE_GROUP;
    }

    public void changePostingMode(boolean onlyAdminsCanPost) {
        this.onlyAdminsCanPost = onlyAdminsCanPost;
    }

    public void recordActivity(Instant at) {
        this.lastActivityAt = at;
    }

    /**
     * The number for a new message in this chat: 1, 2, 3... Safe only while this row is locked
     * (see {@link ConversationAccess#lockConversation}); otherwise two senders could read the same
     * count and both take the same number.
     */
    public long nextMessageNumber() {
        messageCount++;
        return messageCount;
    }

    public UUID getId() {
        return id;
    }

    public ConversationType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public boolean isOnlyAdminsCanPost() {
        return onlyAdminsCanPost;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastActivityAt() {
        return lastActivityAt;
    }
}
