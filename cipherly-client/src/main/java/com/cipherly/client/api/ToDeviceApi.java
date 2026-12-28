package com.cipherly.client.api;

import com.cipherly.common.todevice.SendToDeviceRequest;
import com.cipherly.common.todevice.ToDeviceAckRequest;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.util.List;
import tools.jackson.core.type.TypeReference;

/** Key shares: sending them, and collecting the ones that arrived while this device was offline. */
public final class ToDeviceApi {

    private final HttpJsonClient http;

    public ToDeviceApi(HttpJsonClient http) {
        this.http = http;
    }

    public void send(SendToDeviceRequest request) {
        http.post("/api/to-device", request);
    }

    public List<ToDeviceMessage> pending() {
        return http.get("/api/to-device", new TypeReference<>() { });
    }

    public void acknowledge(List<Long> ids) {
        http.post("/api/to-device/ack", new ToDeviceAckRequest(ids));
    }
}
