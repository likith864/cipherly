package com.cipherly.client.console;

import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.user.UserSummary;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who is logged in, which chat is open, and the last chat list shown (so /open 2 means its second row).
 * Fields are volatile because the WebSocket thread reads them too.
 */
public final class Session {

    private volatile UserSummary me;
    private volatile ConversationDetails openChat;
    private volatile List<ConversationSummary> chatList = List.of();
    private final Map<UUID, String> knownTitles = new ConcurrentHashMap<>();
    private final Inbox inbox = new Inbox();

    public void start(UserSummary loggedInUser) {
        this.me = loggedInUser;
    }

    public void end() {
        me = null;
        openChat = null;
        chatList = List.of();
        knownTitles.clear();
        inbox.clear();
    }

    /** Chats with messages not yet opened. */
    public Inbox inbox() {
        return inbox;
    }

    public UserSummary requireLoggedIn() {
        UserSummary current = me;
        if (current == null) {
            throw new UsageException("Log in first with /login, or create an account with /register");
        }
        return current;
    }

    public boolean isLoggedIn() {
        return me != null;
    }

    /** Empty when logged out. For display; use {@link #requireLoggedIn} when a command needs a user. */
    public Optional<UserSummary> currentUser() {
        return Optional.ofNullable(me);
    }

    public UUID myId() {
        return requireLoggedIn().id();
    }

    public void open(ConversationDetails chat) {
        this.openChat = chat;
        knownTitles.put(chat.id(), chat.title());
        inbox.markRead(chat.id()); // opening shows its latest messages, so nothing in it is unread
    }

    /** Newer details for the open chat, such as its members after someone joined; ignored if it's no longer open. */
    public void refreshOpenChat(ConversationDetails chat) {
        if (isOpen(chat.id())) {
            this.openChat = chat;
        }
    }

    public void closeChat() {
        this.openChat = null;
    }

    public Optional<ConversationDetails> openChat() {
        return Optional.ofNullable(openChat);
    }

    public ConversationDetails requireOpenChat() {
        requireLoggedIn();
        return openChat().orElseThrow(() -> new UsageException("Open a chat first: /chats, then /open <number>"));
    }

    public boolean isOpen(UUID conversationId) {
        ConversationDetails current = openChat;
        return current != null && current.id().equals(conversationId);
    }

    public void rememberChatList(List<ConversationSummary> chats) {
        this.chatList = List.copyOf(chats);
        chats.forEach(chat -> knownTitles.put(chat.id(), chat.title()));
    }

    /** False until the first /chats (or /open) after logging in. */
    public boolean hasChatList() {
        return !chatList.isEmpty();
    }

    public ConversationSummary chatAt(int number) {
        List<ConversationSummary> chats = chatList;
        if (number < 1 || number > chats.size()) {
            throw new UsageException(chats.isEmpty()
                    ? "You have no chats yet. Start one with /dm <username>"
                    : "No chat number " + number + ". You have " + chats.size() + "; /chats lists them");
        }
        return chats.get(number - 1);
    }

    public Optional<String> titleOf(UUID conversationId) {
        ConversationDetails current = openChat;
        if (current != null && current.id().equals(conversationId)) {
            return Optional.of(current.title());
        }
        return Optional.ofNullable(knownTitles.get(conversationId));
    }

    public void rememberTitle(UUID conversationId, String title) {
        knownTitles.put(conversationId, title);
    }

    /** A member of the open chat by username, ignoring case. */
    public Optional<MemberDetails> memberNamed(String username) {
        return openChat().stream()
                .flatMap(chat -> chat.members().stream())
                .filter(member -> member.username().equalsIgnoreCase(username))
                .findFirst();
    }

    public String usernameOf(UUID userId) {
        return openChat().stream()
                .flatMap(chat -> chat.members().stream())
                .filter(member -> member.userId().equals(userId))
                .map(MemberDetails::username)
                .findFirst()
                .orElse("someone");
    }
}
