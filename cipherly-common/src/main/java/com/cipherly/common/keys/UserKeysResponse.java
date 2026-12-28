package com.cipherly.common.keys;

import java.util.UUID;

/** Someone's public keys, as {@link PublishKeysRequest} uploaded them. */
public record UserKeysResponse(UUID userId, String identityKey, String signingKey) {
}
