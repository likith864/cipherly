package com.cipherly.common.todevice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Key shares for members of one chat, one item per member. The server stores and forwards them. */
public record SendToDeviceRequest(@NotNull UUID conversationId,
                                  @NotEmpty @Size(max = 500) List<@Valid @NotNull ToDeviceItem> messages) {
}
