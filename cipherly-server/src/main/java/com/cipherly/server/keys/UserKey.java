package com.cipherly.server.keys;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** A user's public keys. Publishing again (a new device) replaces them. */
@Entity
@Table(name = "user_keys")
public class UserKey {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "identity_key", nullable = false, length = 100)
    private String identityKey;

    @Column(name = "signing_key", nullable = false, length = 100)
    private String signingKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected UserKey() {
    }

    public UserKey(UUID userId, String identityKey, String signingKey, Instant createdAt) {
        this.userId = userId;
        replace(identityKey, signingKey, createdAt);
    }

    public final void replace(String newIdentityKey, String newSigningKey, Instant now) {
        this.identityKey = newIdentityKey;
        this.signingKey = newSigningKey;
        this.createdAt = now;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getIdentityKey() {
        return identityKey;
    }

    public String getSigningKey() {
        return signingKey;
    }
}
