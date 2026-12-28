package com.cipherly.client.console;

import com.cipherly.client.api.ApiException;
import com.cipherly.client.console.ConsoleIO.Tone;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.common.conversation.ConversationDetails;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The read-run-print loop. A line starting with "/" runs a command; anything else is sent as a
 * message to the open chat. Errors are printed, and the loop carries on.
 */
public final class ConsoleApp {

    private static final Pattern INVISIBLE_PREFIX = Pattern.compile("^[\\uFEFF\\u200B\\u200C\\u200D\\u2060]+");

    private final ConsoleIO io;
    private final Session session;
    private final CommandRegistry commands;
    private final ChatCommands chatCommands;
    private final RealtimeConnection realtime;
    private boolean running = true;

    public ConsoleApp(ConsoleIO io, Session session, CommandRegistry commands, ChatCommands chatCommands,
                      RealtimeConnection realtime) {
        this.io = io;
        this.session = session;
        this.commands = commands;
        this.chatCommands = chatCommands;
        this.realtime = realtime;
        commands.register("help", "/help", "Show this list", arguments -> printHelp());
        commands.register("clear", "/clear", "Clear the screen, keeping only the open chat", arguments -> clear());
        commands.register("quit", "/quit", "Exit Cipherly (or Ctrl+C on an empty line)", arguments -> running = false);
    }

    public void run() {
        io.setCompletions(commands.all().stream().map(command -> "/" + command.name()).toList());
        io.setStatus(this::statusLeft, this::statusRight);
        io.setChatOnScreen(() -> session.openChat().isPresent());
        io.setNotices(this::notices);
        io.enterFullScreen();
        printWelcome();
        while (running) {
            String line = io.readInput();
            if (line == null) {
                break;
            }
            handle(withoutInvisiblePrefix(line).strip());
        }
    }

    private void handle(String line) {
        if (line.isEmpty()) {
            return;
        }
        try {
            if (isCommand(line)) {
                runCommand(line.substring(1));
            } else {
                chatCommands.sendText(line);
            }
        } catch (UsageException | ApiException | IllegalStateException e) {
            io.error(e.getMessage());
        }
    }

    /** "/chats", or "\chats" for anyone who reaches for the backslash. */
    private static boolean isCommand(String line) {
        return line.startsWith("/") || line.startsWith("\\");
    }

    /** Some terminals put a byte-order mark or zero-width space before pasted text, hiding the "/". */
    private static String withoutInvisiblePrefix(String line) {
        return INVISIBLE_PREFIX.matcher(line).replaceFirst("");
    }

    private void runCommand(String commandLine) {
        String[] parts = commandLine.split("\\s+", 2);
        Optional<Command> command = commands.find(parts[0].toLowerCase(Locale.ROOT));
        if (command.isEmpty()) {
            throw new UsageException("Unknown command /" + parts[0] + ". Type /help");
        }
        command.get().handler().run(parts.length > 1 ? parts[1] : "");
    }

    /** Left side of the divider above the input: who you are talking to. Also called from the timer thread. */
    private String statusLeft() {
        return session.currentUser()
                .map(me -> session.openChat()
                        .map(ConsoleApp::describe)
                        .orElse(me.username() + " · no chat open · /chats"))
                .orElse("not logged in · /register or /login");
    }

    private static String describe(ConversationDetails chat) {
        String kind = chat.type().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return chat.title() + " · " + kind + " · " + chat.members().size() + " members";
    }

    /** Right side of the divider: whether live updates are flowing. */
    private String statusRight() {
        if (!session.isLoggedIn()) {
            return "";
        }
        return realtime.isConnected() ? "● live" : "○ offline";
    }

    /** Inside a chat, only a new arrival (for a while); outside, every unread chat. */
    private List<String> notices() {
        Inbox inbox = session.inbox();
        return session.openChat().isPresent()
                ? inbox.latestArrival(ConsoleIO.FLASH_DURATION).map(List::of).orElse(List.of())
                : inbox.listedChats();
    }

    /** With a chat open, the screen is redrawn with just that chat; otherwise it is left empty. */
    private void clear() {
        session.openChat().ifPresentOrElse(chatCommands::open, io::clearScreen);
    }

    private void printWelcome() {
        io.println("Cipherly", Tone.HEADING);
        io.println("Type /register or /login to start. /help lists every command; Tab completes them.", Tone.MUTED);
        io.println("Ctrl+C clears what you typed, or quits on an empty line.", Tone.MUTED);
        io.println("");
    }

    private void printHelp() {
        io.heading("Commands");
        commands.all().forEach(command ->
                io.println(String.format("  %-28s %s", command.usage(), command.description())));
        io.println("  Anything without a / is sent to the open chat.", Tone.MUTED);
    }
}
