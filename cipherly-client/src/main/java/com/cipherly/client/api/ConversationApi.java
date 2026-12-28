package com.cipherly.client.api;

import com.cipherly.common.PageResponse;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.CreateConversationRequest;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.SendMessageRequest;
import java.util.List;
import java.util.UUID;
import tools.jackson.core.type.TypeReference;

public final class ConversationApi {

    private static final int CHAT_LIST_SIZE = 50;

    private final HttpJsonClient http;

    public ConversationApi(HttpJsonClient http) {
        this.http = http;
    }

    /** New chats are end-to-end encrypted: secure by default. */
    public ConversationDetails startDirectChat(UUID participantId) {
        return http.post("/api/conversations",
                new CreateConversationRequest(ConversationType.SECURE_DIRECT, participantId), ConversationDetails.class);
    }

    public List<ConversationSummary> list() {
        PageResponse<ConversationSummary> page = http.get(
                "/api/conversations?page=0&size=" + CHAT_LIST_SIZE, new TypeReference<>() { });
        return page.content();
    }

    public ConversationDetails details(UUID conversationId) {
        return http.get("/api/conversations/" + conversationId, ConversationDetails.class);
    }

    /** Sends over HTTP; used only when the live connection is down. */
    public MessageResponse send(UUID conversationId, SendMessageRequest request) {
        return http.post("/api/conversations/" + conversationId + "/messages", request, MessageResponse.class);
    }

    /** A message by its number in the chat ([#3] is 3). */
    public MessageResponse messageByNumber(UUID conversationId, long number) {
        return http.get("/api/conversations/" + conversationId + "/messages/" + number, MessageResponse.class);
    }

    /** The latest messages, newest first. Fetching them also marks the chat as read on the server. */
    public List<MessageResponse> latestMessages(UUID conversationId, int count) {
        return http.get("/api/conversations/" + conversationId + "/messages?size=" + count,
                new TypeReference<>() { });
    }
}
