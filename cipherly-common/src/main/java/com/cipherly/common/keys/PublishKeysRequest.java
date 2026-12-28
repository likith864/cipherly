package com.cipherly.common.keys;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A device's public keys, Base64 of their standard X.509 encoding. The private halves never leave
 * the device.
 *
 * @param identityKey X25519, used to set up the secure channel for key shares
 * @param signingKey  Ed25519, used to sign key shares
 */
public record PublishKeysRequest(@NotBlank @Size(max = 100) String identityKey,
                                 @NotBlank @Size(max = 100) String signingKey) {
}
