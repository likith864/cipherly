package com.cipherly.common.realtime;

/** STOMP destinations, shared so the server and the client can never disagree on a spelling. */
public final class Destinations {

    public static final String ENDPOINT = "/ws";

    public static final String MESSAGES = "/user/queue/messages";
    public static final String RECEIPTS = "/user/queue/receipts";
    public static final String ERRORS = "/user/queue/errors";
    /** Key shares for secure chats. */
    public static final String TO_DEVICE = "/user/queue/to-device";
    /** People joining or leaving a group. */
    public static final String MEMBERSHIP = "/user/queue/membership";

    public static final String ACK = "/app/messages/ack";

    private Destinations() {
    }

    public static String send(Object conversationId) {
        return "/app/conversations/" + conversationId + "/send";
    }
}
