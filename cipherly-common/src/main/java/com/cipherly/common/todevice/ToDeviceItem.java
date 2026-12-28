package com.cipherly.common.todevice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** One sealed key share for one member; only that member's device can open it. */
public record ToDeviceItem(@NotNull UUID recipientId, @NotBlank @Size(max = 4000) String ciphertext) {
}
