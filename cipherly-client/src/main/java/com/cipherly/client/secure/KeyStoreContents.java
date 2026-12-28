package com.cipherly.client.secure;

import com.cipherly.client.crypto.DeviceKeys;
import com.cipherly.client.crypto.InboundSession;
import com.cipherly.client.crypto.OutboundSession;
import java.util.Map;
import java.util.UUID;

/**
 * Everything secret this device keeps: its own keys, its sessions (one per chat it has sent in),
 * and every session key it has received.
 *
 * @param outbound by chat id
 * @param inbound  by session id
 */
public record KeyStoreContents(DeviceKeys device, Map<UUID, OutboundSession> outbound,
                               Map<String, InboundSession> inbound) {

    public KeyStoreContents {
        outbound = Map.copyOf(outbound);
        inbound = Map.copyOf(inbound);
    }

    public static KeyStoreContents fresh(DeviceKeys device) {
        return new KeyStoreContents(device, Map.of(), Map.of());
    }
}
