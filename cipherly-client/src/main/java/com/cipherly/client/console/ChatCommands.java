package com.cipherly.client.console;

import com.cipherly.client.api.ConversationApi;
import com.cipherly.client.api.MessageApi;
import com.cipherly.client.api.UserApi;
import com.cipherly.client.console.ConsoleIO.Tone;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.client.secure.SecureMessaging;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptResponse;
import com.cipherly.common.message.SendMessageRequest;
import com.cipherly.common.user.UserSummary;
import com.cipherly.common.message.DeliveryStatus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

/** Finding people, listing and opening chats, and sending messages. */
public final class ChatCommands {

    private static final int HISTORY_SIZE = 20;

    private final ConsoleIO io;
    private final Session session;
    private final UserApi userApi;
    private final ConversationApi conversationApi;
    private final MessageApi messageApi;
    private final RealtimeConnection realtime;
    private final MessageFormatter formatter;
    private final SecureMessaging secure;

    public ChatCommands(ConsoleIO io, Session session, UserApi userApi, ConversationApi conversationApi,
                        MessageApi messageApi, RealtimeConnection realtime, MessageFormatter formatter,
                        SecureMessaging secure) {
        this.io = io;
        this.session = session;
        this.userApi = userApi;
        this.conversationApi = conversationApi;
        this.messageApi = messageApi;
        this.realtime = realtime;
        this.formatter = formatter;
        this.secure = secure;
    }

    public void registerInto(CommandRegistry registry) {
        registry.register("users", "/users <name>", "Find people by username or name", this::searchUsers);
        registry.register("dm", "/dm <username>", "Open a direct chat with someone", this::directMessage);
        registry.register("chats", "/chats", "List your chats, most recent first", arguments -> listChats());
        registry.register("open", "/open <number>", "Open a chat from the /chats list", this::openByNumber);
        registry.register("close", "/close", "Close the open chat", arguments -> closeChat());
        registry.register("reply", "/reply <number> <text>", "Reply to a message, such as /reply 3 ok", this::reply);
        registry.register("info", "/info <number>", "Who received and read your message", this::info);
    }

    /** Anything typed without a slash is sent to the open chat. */
    public void sendText(String text) {
        send(text, null);
    }

    private void searchUsers(String query) {
        session.requireLoggedIn();
        requireArgument(query, "/users <name>");
        List<UserSummary> users = userApi.search(query.trim());
        io.heading("People matching \"" + query.trim() + "\"", users.size());
        if (users.isEmpty()) {
            io.println("  Nobody found. Search by username or name", Tone.MUTED);
        }
        UUID myId = session.myId();
        users.forEach(user -> io.println("  " + user.username() + " (" + user.name() + ")"
                + (user.id().equals(myId) ? "  (you)" : "")));
    }

    private void directMessage(String username) {
        session.requireLoggedIn();
        requireArgument(username, "/dm <username>");
        UserSummary other = userApi.findByUsername(username.trim())
                .orElseThrow(() -> new UsageException("No user named " + username.trim() + ". Try /users"));
        open(conversationApi.startDirectChat(other.id()));
    }

    private void listChats() {
        session.requireLoggedIn();
        List<ConversationSummary> chats = conversationApi.list();
        session.rememberChatList(chats);
        io.heading("Your chats", chats.size());
        if (chats.isEmpty()) {
            io.println("  No chats yet. Start one with /dm <username> or /group create <name>", Tone.MUTED);
        }
        for (int i = 0; i < chats.size(); i++) {
            ConversationSummary chat = chats.get(i);
            io.println("  " + (i + 1) + ". " + chat.title() + "  (" + chat.type().name().toLowerCase(Locale.ROOT) + ")");
        }
    }

    private void openByNumber(String number) {
        session.requireLoggedIn();
        requireArgument(number, "/open <number>");
        if (!session.hasChatList()) {
            // Numbers refer to the list last shown; with none shown yet, fetch it in the same order /chats would.
            session.rememberChatList(conversationApi.list());
        }
        open(conversationApi.details(session.chatAt(parseNumber(number.trim(), "/open <number>")).id()));
    }

    /** A fresh screen with the latest messages, oldest at the top. Loading them marks the chat as read. */
    void open(ConversationDetails chat) {
        session.open(chat);
        io.clearScreen();
        io.println(formatter.chatHeader(chat), Tone.HEADING);
        List<MessageResponse> newestFirst = conversationApi.latestMessages(chat.id(), HISTORY_SIZE);
        if (newestFirst.isEmpty()) {
            io.println("  (no messages yet; type to send one)", Tone.MUTED);
        }
        newestFirst.reversed().stream().map(secure::reveal).forEach(this::show);
    }

    private void show(MessageResponse message) {
        UUID myId = session.myId();
        io.chatMessage(formatter.message(message, myId), formatter.isMine(message, myId));
    }

    private void closeChat() {
        session.closeChat();
        io.clearScreen();
    }

    private void reply(String arguments) {
        String usage = "/reply <number> <text>";
        String[] parts = requireArgument(arguments, usage).trim().split("\\s+", 2);
        if (parts.length < 2) {
            throw new UsageException("Usage: " + usage);
        }
        send(parts[1], messageIdOf(parts[0], usage));
    }

    private void info(String number) {
        String usage = "/info <number>";
        String typed = requireArgument(number, usage).trim();
        List<ReceiptResponse> receipts = messageApi.receipts(messageIdOf(typed, usage));
        String shown = MessageFormatter.messageNumber(parseMessageNumber(typed, usage));
        if (receipts.isEmpty()) {
            io.heading("Who received " + shown);
            io.println("  Nobody else is in this chat.", Tone.MUTED);
            return;
        }
        long readCount = receipts.stream().filter(receipt -> receipt.status() == DeliveryStatus.READ).count();
        io.heading("Who received " + shown + " · read by " + readCount + " of " + receipts.size());
        // The server sends them read first, then delivered, then not yet delivered; keep that order.
        receipts.stream()
                .collect(Collectors.groupingBy(ReceiptResponse::status, LinkedHashMap::new, Collectors.toList()))
                .forEach((status, group) -> {
                    io.println("  " + formatter.receiptGroupTitle(status));
                    group.forEach(receipt -> io.println(formatter.receipt(receipt), Tone.MUTED));
                });
    }

    /**
     * Encrypted first if the chat is secure. Over the live connection if there is one; the server
     * echoes the saved message back to us.
     */
    private void send(String text, Long replyToMessageId) {
        ConversationDetails chat = session.requireOpenChat();
        SendMessageRequest request = secure.prepare(chat, text, replyToMessageId);
        if (realtime.isConnected()) {
            realtime.send(chat.id(), request);
        } else {
            show(secure.reveal(conversationApi.send(chat.id(), request)));
        }
    }

    private static String requireArgument(String argument, String usage) {
        if (argument == null || argument.isBlank()) {
            throw new UsageException("Usage: " + usage);
        }
        return argument;
    }

    private static int parseNumber(String text, String usage) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new UsageException("Usage: " + usage);
        }
    }

    /**
     * "3", "#3" or "[#3]" means message number 3 in the open chat. The server turns that into the
     * message itself, whose id the API needs.
     */
    private long messageIdOf(String number, String usage) {
        ConversationDetails chat = session.requireOpenChat();
        return conversationApi.messageByNumber(chat.id(), parseMessageNumber(number, usage)).id();
    }

    /** Accepts 3, #3 or [#3], the way numbers are shown on screen. */
    private static long parseMessageNumber(String number, String usage) {
        try {
            return Long.parseLong(number.replaceAll("[\\[\\]#]", ""));
        } catch (NumberFormatException e) {
            throw new UsageException("Usage: " + usage);
        }
    }
}
