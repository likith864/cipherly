package com.cipherly.server.todevice;

import com.cipherly.common.todevice.ToDeviceMessage;
import java.util.UUID;

/** Published when a key share is saved; pushed to the recipient after the transaction commits. */
public record ToDeviceSentEvent(UUID recipientId, ToDeviceMessage message) {
}
