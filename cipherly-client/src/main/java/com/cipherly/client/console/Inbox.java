package com.cipherly.client.console;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Chats with messages you haven't opened yet, one entry per chat, newest first. A chat leaves the
 * inbox when it is opened. Live messages arrive on the WebSocket thread, so every method is synchronized.
 */
public final class Inbox {

    /** Outside a chat, at most this many chats are listed; older ones stay counted but hidden. */
    static final int MAX_LISTED = 5;

    private record Entry(String preview, int unread) {
    }

    /** Insertion order is arrival order, so the newest chat is the last key. */
    private final LinkedHashMap<UUID, Entry> byChat = new LinkedHashMap<>();
    private final Clock clock;
    private Instant lastArrival;

    public Inbox() {
        this(Clock.systemUTC());
    }

    Inbox(Clock clock) {
        this.clock = clock;
    }

    /** {@code preview} is the line to show, such as "NewGroup1 › test: hoho  21:26". */
    public synchronized void add(UUID chatId, String preview) {
        Entry previous = byChat.remove(chatId); // removing first moves the chat to the newest position
        byChat.put(chatId, new Entry(preview, previous == null ? 1 : previous.unread() + 1));
        lastArrival = clock.instant();
    }

    public synchronized void markRead(UUID chatId) {
        byChat.remove(chatId);
    }

    public synchronized void clear() {
        byChat.clear();
        lastArrival = null;
    }

    /** Outside a chat: "NewGroup1 › test: hoho  21:26  (3 new)", newest first, at most {@link #MAX_LISTED}. */
    public synchronized List<String> listedChats() {
        List<String> lines = new ArrayList<>();
        for (Entry entry : byChat.reversed().values()) {
            if (lines.size() == MAX_LISTED) {
                break;
            }
            lines.add(entry.preview() + (entry.unread() > 1 ? "  (" + entry.unread() + " new)" : ""));
        }
        return lines;
    }

    /**
     * Inside a chat: "New message in NewGroup1 › test: hoho  (+2 more)" for a while after it arrives,
     * then empty. The chats stay in the inbox either way, so they are listed once the chat is closed.
     */
    public synchronized Optional<String> latestArrival(Duration shownFor) {
        if (byChat.isEmpty() || lastArrival == null || clock.instant().isAfter(lastArrival.plus(shownFor))) {
            return Optional.empty();
        }
        Map.Entry<UUID, Entry> newest = byChat.lastEntry();
        int others = totalUnread() - 1;
        return Optional.of("New message in " + newest.getValue().preview()
                + (others > 0 ? "  (+" + others + " more)" : ""));
    }

    private int totalUnread() {
        return byChat.values().stream().mapToInt(Entry::unread).sum();
    }
}
