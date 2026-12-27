package com.cipherly.common.message;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Sent by a recipient to say messages reached their device (DELIVERED) or were seen (READ). */
public record AckRequest(@NotEmpty @Size(max = 500) List<@NotNull Long> messageIds, @NotNull DeliveryStatus status) {
}
