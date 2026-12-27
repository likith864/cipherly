package com.cipherly.client.console;

import com.cipherly.client.api.ApiException;
import com.cipherly.client.api.ConversationApi;
import com.cipherly.client.api.MessageApi;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.client.realtime.RealtimeListener;
import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.common.conversation.ConversationDetails;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Prints what arrives live and acknowledges it: READ if the chat is open on screen,
 * otherwise DELIVERED (it reached this device, but nobody has looked yet).
 */
public final class LiveUpdates implements RealtimeListener {

    private final ConsoleIO io;
    private final Session session;
    private final MessageFormatter formatter;
    private final RealtimeConnection realtime;
    private final ConversationApi conversationApi;
    private final MessageApi messageApi;
    private final LiveReceipts receipts = new LiveReceipts();

    public LiveUpdates(ConsoleIO io, Session session, MessageFormatter formatter, RealtimeConnection realtime,
                       ConversationApi conversationApi, MessageApi messageApi) {
        this.io = io;
        this.session = session;
        this.formatter = formatter;
        this.realtime = realtime;
        this.conversationApi = conversationApi;
        this.messageApi = messageApi;
    }

    /**
     * Messages that arrived while this device was offline (before login, or while the link was
     * down): the open chat's are shown, the rest go to the inbox, and the server is told.
     */
    public void catchUp() {
        List<MessageResponse> waiting = messageApi.undelivered().stream()
                .sorted(Comparator.comparingLong(MessageResponse::id)) // oldest first, so the newest chat ends on top
                .toList();
        List<Long> read = new ArrayList<>();
        List<MessageResponse> forInbox = new ArrayList<>();
        for (MessageResponse message : waiting) {
            if (session.isOpen(message.conversationId())) {
                io.chatMessage(formatter.message(message, session.myId()), false);
                read.add(message.id());
            } else {
                forInbox.add(message);
            }
        }
        if (!forInbox.isEmpty()) {
            addToInbox(forInbox);
            messageApi.acknowledge(forInbox.stream().map(MessageResponse::id).toList(), DeliveryStatus.DELIVERED);
        }
        if (!read.isEmpty()) {
            messageApi.acknowledge(read, DeliveryStatus.READ);
        }
    }

    @Override
    public void onMessage(MessageResponse message) {
        if (!session.isLoggedIn()) {
            return;
        }
        boolean mine = formatter.isMine(message, session.myId());
        boolean onScreen = session.isOpen(message.conversationId());

        if (onScreen) {
            io.chatMessage(formatter.message(message, session.myId()), mine);
        } else if (!mine) {
            addToInbox(List.of(message));
        }
        if (!mine) {
            realtime.acknowledge(List.of(message.id()), onScreen ? DeliveryStatus.READ : DeliveryStatus.DELIVERED);
        }
    }

    /** Messages for chats that aren't open go to the inbox at the bottom of the screen, oldest first. */
    public void addToInbox(List<MessageResponse> messages) {
        UUID myId = session.myId();
        messages.forEach(message -> session.inbox().add(message.conversationId(),
                formatter.notification(titleOf(message.conversationId()), message, myId)));
        io.refreshNotices();
    }

    /** Asks the server for a chat's name the first time a message arrives from it. */
    private String titleOf(UUID conversationId) {
        return session.titleOf(conversationId).orElseGet(() -> {
            try {
                String title = conversationApi.details(conversationId).title();
                session.rememberTitle(conversationId, title);
                return title;
            } catch (ApiException e) {
                return "a chat";
            }
        });
    }

    @Override
    public void onReceipt(ReceiptUpdate update) {
        Optional<ConversationDetails> chat = session.openChat();
        if (chat.isEmpty() || !chat.get().id().equals(update.conversationId())) {
            return;
        }
        var statuses = receipts.record(update.conversationId(), update.messageNumber(),
                session.usernameOf(update.userId()), update.status());
        int recipients = chat.get().members().size() - 1; // everyone but the sender
        io.flash(formatter.receiptSummary(update.messageNumber(), statuses, recipients), ConsoleIO.Tone.MUTED);
    }

    @Override
    public void onError(RealtimeError error) {
        io.error(error.detail());
    }

    @Override
    public void onDisconnected() {
        io.error("Lost the live connection. Reconnecting...");
    }

    @Override
    public void onReconnected() {
        io.flash("Back online", ConsoleIO.Tone.MUTED);
        try {
            catchUp();
        } catch (ApiException e) {
            io.error(e.getMessage());
        }
    }

    @Override
    public void onSessionEnded() {
        io.error("Your session has expired. Use /login");
    }
}
