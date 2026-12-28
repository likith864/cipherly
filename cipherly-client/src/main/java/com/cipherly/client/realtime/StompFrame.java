package com.cipherly.client.realtime;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * One STOMP frame: a command line, header lines, a blank line, then the body.
 * On the wire each frame ends with a NUL character.
 */
public record StompFrame(String command, Map<String, String> headers, String body) {

    static final char END = '\0';

    public static StompFrame of(String command, Map<String, String> headers, String body) {
        return new StompFrame(command, headers, body);
    }

    public String header(String name) {
        return headers.get(name);
    }

    String serialize() {
        StringBuilder frame = new StringBuilder(command).append('\n');
        headers.forEach((name, value) -> frame.append(name).append(':').append(value).append('\n'));
        return frame.append('\n').append(body).append(END).toString();
    }

    static StompFrame parse(String raw) {
        int bodyStart = raw.indexOf("\n\n");
        String head = bodyStart < 0 ? raw : raw.substring(0, bodyStart);
        String body = bodyStart < 0 ? "" : raw.substring(bodyStart + 2);
        String[] lines = head.split("\n");
        Map<String, String> headers = new LinkedHashMap<>();
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon > 0) {
                headers.putIfAbsent(lines[i].substring(0, colon), lines[i].substring(colon + 1));
            }
        }
        return new StompFrame(lines[0], headers, body);
    }
}
