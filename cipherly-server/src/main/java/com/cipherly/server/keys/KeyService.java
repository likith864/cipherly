package com.cipherly.server.keys;

import com.cipherly.common.keys.PublishKeysRequest;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.server.error.BusinessRuleException;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.spec.X509EncodedKeySpec;
import java.time.Clock;
import java.util.Base64;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The key directory: stores and serves public keys only. */
@Service
@Transactional
public class KeyService {

    private final UserKeyRepository repository;
    private final Clock clock;

    public KeyService(UserKeyRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public UserKeysResponse publish(UUID userId, PublishKeysRequest request) {
        requirePublicKey("X25519", request.identityKey(), "identityKey");
        requirePublicKey("Ed25519", request.signingKey(), "signingKey");
        UserKey key = repository.findById(userId)
                .map(existing -> {
                    existing.replace(request.identityKey(), request.signingKey(), clock.instant());
                    return existing;
                })
                .orElseGet(() -> new UserKey(userId, request.identityKey(), request.signingKey(), clock.instant()));
        return toResponse(repository.save(key));
    }

    @Transactional(readOnly = true)
    public UserKeysResponse keysOf(UUID userId) {
        return repository.findById(userId)
                .map(KeyService::toResponse)
                .orElseThrow(() -> new KeysNotPublishedException(userId));
    }

    /** Only a real public key of the right kind gets stored; anything else would break key sharing later. */
    private static void requirePublicKey(String algorithm, String base64, String field) {
        try {
            KeyFactory.getInstance(algorithm).generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new BusinessRuleException(field + " must be a Base64 " + algorithm + " public key");
        }
    }

    private static UserKeysResponse toResponse(UserKey key) {
        return new UserKeysResponse(key.getUserId(), key.getIdentityKey(), key.getSigningKey());
    }
}
