package com.cipherly.common.todevice;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The key shares this device has safely stored, so the server stops handing them out. */
public record ToDeviceAckRequest(@NotEmpty @Size(max = 500) List<@NotNull Long> ids) {
}
