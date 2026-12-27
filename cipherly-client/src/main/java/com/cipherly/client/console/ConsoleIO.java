package com.cipherly.client.console;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jline.reader.Candidate;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.DefaultParser;
import org.jline.reader.impl.LineReaderImpl;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStyle;
import org.jline.utils.InfoCmp.Capability;

/**
 * The screen, through JLine. Full-screen layout, from the bottom up:
 * <pre>
 *   ❯ the input line
 *   ── Rahul · direct · 2 members ─────── ● live ──   the divider: open chat and connection
 *     ✓✓ #13 read by rahul                             a flash line, gone after 15 seconds
 *   ...                                                 output, scrolling up
 * </pre>
 *
 * <p>Live messages arrive on the WebSocket thread while the main thread is waiting for input;
 * {@link LineReader#printAbove} prints them above the input and redraws whatever the user had
 * typed, so the two never get mixed on one line.
 *
 * <p>This is the only class that knows about JLine (a boundary, Clean Code chapter 8).
 */
public final class ConsoleIO implements AutoCloseable {

    /** How a line looks. Callers say what a line is; this class decides the colours. */
    public enum Tone { PLAIN, HEADING, MINE, MUTED, NOTICE, ERROR }

    private static final String INPUT_MARKER = "❯ ";
    private static final char PASSWORD_MASK = '*';
    /** How long a flash line, or the "New message in ..." line inside a chat, stays. */
    static final Duration FLASH_DURATION = Duration.ofSeconds(15);
    /** Flash line, divider and input line; notice lines come on top of these. */
    private static final int INPUT_AREA_HEIGHT = 3;
    /** Used when the terminal can't report its width. */
    private static final int FALLBACK_WIDTH = 60;
    /** A message wraps at this share of the screen width, like a chat bubble. */
    private static final double BUBBLE_WIDTH_SHARE = 0.7;
    private static final int MIN_BUBBLE_WIDTH = 20;

    private final Terminal terminal;
    private final LineReader reader;
    private final ScheduledExecutorService flashTimer = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "flash-timer");
        thread.setDaemon(true); // never keeps the app running after /quit
        return thread;
    });
    private volatile List<String> completions = List.of();
    private boolean fullScreen;
    private Supplier<String> statusLeft = () -> "";
    private Supplier<String> statusRight = () -> "";
    private BooleanSupplier chatOnScreen = () -> false;
    private Supplier<List<String>> notices = List::of;
    /** The flash line now showing, or null. */
    private AttributedString flash;
    /** What the input line starts with right now: "❯ " or a question. */
    private AttributedString inputLineStart = AttributedString.EMPTY;
    private ScheduledFuture<?> flashExpiry;

    public ConsoleIO() {
        this(systemTerminal());
    }

    /** For tests: a terminal over in-memory streams, so what the commands print can be checked. */
    ConsoleIO(Terminal terminal) {
        this.terminal = terminal;
        reader = LineReaderBuilder.builder()
                .terminal(terminal)
                .appName("cipherly")
                .parser(plainTextParser())
                .completer((lineReader, line, candidates) -> {
                    if (line.wordIndex() == 0) {
                        completions.forEach(word -> candidates.add(new Candidate(word)));
                    }
                })
                // Without this, JLine treats "!" as shell-style history expansion: "hi!!" would be rewritten.
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true)
                .build();
    }

    private static Terminal systemTerminal() {
        try {
            return TerminalBuilder.builder()
                    .system(true)
                    // JNI works the same on every Java from 21 up; FFM is newer and only fully supported from 22.
                    .ffm(false)
                    .dumb(true) // piped input or an IDE window: fall back to plain lines instead of failing
                    .encoding(StandardCharsets.UTF_8)
                    .build();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot open the terminal", e);
        }
    }

    /**
     * JLine's default parser follows shell rules: "don't" has an unclosed quote, and a trailing "\"
     * continues the line, so it would wait for more input. Chat text is not shell syntax.
     */
    private static DefaultParser plainTextParser() {
        DefaultParser parser = new DefaultParser();
        parser.setQuoteChars(new char[0]);
        parser.setEscapeChars(new char[0]);
        return parser;
    }

    /** Switches to the terminal's alternate screen, as vim and less do; {@link #close} switches back. */
    public synchronized void enterFullScreen() {
        fullScreen = terminal.puts(Capability.enter_ca_mode);
        clearScreen();
    }

    /**
     * Clears the screen and moves the cursor to the bottom, so new lines appear just above the input.
     * The flash line goes too: it is part of the prompt, so it would otherwise be drawn again.
     */
    public synchronized void clearScreen() {
        dropFlash();
        terminal.puts(Capability.clear_screen);
        int blankLines = terminal.getHeight() - INPUT_AREA_HEIGHT - noticeLines().size();
        for (int i = 0; i < blankLines; i++) {
            terminal.writer().println();
        }
        terminal.flush();
    }

    /** Words Tab can complete at the start of a line, such as "/chats". */
    public void setCompletions(Collection<String> words) {
        completions = List.copyOf(words);
    }

    /**
     * What the divider shows. Suppliers, because the divider is redrawn later (when a flash line
     * expires), and by then the chat or the connection may have changed.
     */
    public synchronized void setStatus(Supplier<String> left, Supplier<String> right) {
        statusLeft = left;
        statusRight = right;
    }

    public void println(String text) {
        println(text, Tone.PLAIN);
    }

    /** Tells ConsoleIO whether a chat is on screen, so one-line results don't push it up. */
    public void setChatOnScreen(BooleanSupplier chatOnScreen) {
        this.chatOnScreen = chatOnScreen;
    }

    /**
     * A one-line result such as "Logged out." With a chat on screen it is a flash line that goes
     * after 15 seconds or at the next Enter, so the conversation stays in view; otherwise a normal line.
     */
    public void confirm(String text) {
        if (fullScreen && chatOnScreen.getAsBoolean()) {
            flash(text, Tone.PLAIN);
        } else {
            println(text);
        }
    }

    /**
     * The lines between the flash line and the divider: unread chats, or inside a chat the newest
     * arrival. A supplier, because they are redrawn whenever the prompt is.
     */
    public synchronized void setNotices(Supplier<List<String>> notices) {
        this.notices = notices;
    }

    /**
     * Redraws the notice lines now, and once more when the "New message in ..." line inside a chat
     * should have gone (the supplier decides that from the time).
     */
    public synchronized void refreshNotices() {
        redrawPromptIfReading();
        flashTimer.schedule(this::redrawNotices, FLASH_DURATION.plusMillis(200).toMillis(), TimeUnit.MILLISECONDS);
    }

    private synchronized void redrawNotices() {
        redrawPromptIfReading();
    }

    /**
     * Inside a chat always exactly one line (blank when there is nothing new), so messages arriving
     * there never change the prompt's height. Outside a chat, one line per unread chat.
     */
    private List<AttributedString> noticeLines() {
        List<String> texts = notices.get();
        if (chatOnScreen.getAsBoolean()) {
            texts = texts.isEmpty() ? List.of("") : texts.subList(0, 1);
        }
        int width = screenWidth();
        return texts.stream()
                .map(text -> {
                    AttributedString line = new AttributedString(text.isEmpty() ? "" : "  " + oneLine(text),
                            styleOf(Tone.NOTICE));
                    return line.columnLength() > width ? line.columnSubSequence(0, width) : line;
                })
                .toList();
    }

    /** Starts a block of output: a blank line, then a title, so it stands apart from what is above it. */
    public void heading(String title) {
        heading(title, Tone.HEADING);
    }

    public void heading(String title, Tone tone) {
        println("");
        println(title, tone);
    }

    /** A heading with a count, such as "Your chats · 3 results". */
    public void heading(String title, int count) {
        heading(title + " · " + count + (count == 1 ? " result" : " results"));
    }

    /**
     * Always through printAbove: it takes JLine's lock and handles both cases itself (above the
     * prompt while reading, a plain line otherwise). Checking isReading() first and then writing
     * would be two steps; if JLine drew a new prompt in between (which happens right after Enter,
     * just when your own message comes back from the server), the line landed on the prompt and
     * was painted over.
     */
    public synchronized void println(String text, Tone tone) {
        reader.printAbove(new AttributedString(text, styleOf(tone)));
    }

    /**
     * A chat message, like a messaging app: someone else's on the left, yours on the right in your
     * colour. Long messages wrap at 70% of the width, so a "bubble" never runs edge to edge.
     */
    public synchronized void chatMessage(String text, boolean mine) {
        int width = screenWidth();
        int bubbleWidth = Math.max(MIN_BUBBLE_WIDTH, (int) (width * BUBBLE_WIDTH_SHARE));
        for (String line : wrap(text, bubbleWidth)) {
            if (mine) {
                println(" ".repeat(Math.max(0, width - columns(line))) + line, Tone.MINE);
            } else {
                println(line, Tone.PLAIN);
            }
        }
    }

    /** Splits at spaces so no line is wider than maxColumns; a word longer than that is cut. */
    static List<String> wrap(String text, int maxColumns) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = null;
        for (String word : text.split(" ", -1)) {
            for (AttributedString piece : new AttributedString(word).columnSplitLength(maxColumns)) {
                String part = piece.toString();
                if (line == null) {
                    line = new StringBuilder(part);
                } else if (columns(line) + 1 + columns(part) > maxColumns) {
                    lines.add(line.toString());
                    line = new StringBuilder(part);
                } else {
                    line.append(' ').append(part);
                }
            }
        }
        if (line != null) {
            lines.add(line.toString());
        }
        return lines;
    }

    /** "Validation failed\n  email: invalid" becomes "Validation failed · email: invalid". */
    static String oneLine(String text) {
        return text.strip().replaceAll("\\s*\\R\\s*", " · ");
    }

    /** Screen columns, not characters: an emoji takes two. */
    private static int columns(CharSequence text) {
        return new AttributedString(text).columnLength();
    }

    /** One column short of the width, so a full line doesn't make the terminal wrap. */
    private int screenWidth() {
        return terminal.getWidth() > 0 ? terminal.getWidth() - 1 : FALLBACK_WIDTH;
    }

    /** A flash line in red. Before the full screen starts (nothing to flash on yet), a plain line. */
    public void error(String message) {
        if (fullScreen) {
            flash("! " + message, Tone.ERROR);
        } else {
            println("! " + message, Tone.ERROR);
        }
    }

    /**
     * Shows one line just above the divider for 15 seconds. A newer flash replaces it. A message
     * with several lines (such as field errors) is folded into one, so the prompt keeps its height.
     */
    public synchronized void flash(String text, Tone tone) {
        AttributedString shown = new AttributedString("  " + oneLine(text), styleOf(tone));
        flash = shown;
        if (flashExpiry != null) {
            flashExpiry.cancel(false);
        }
        flashExpiry = flashTimer.schedule(() -> clearFlash(shown), FLASH_DURATION.toMillis(), TimeUnit.MILLISECONDS);
        redrawPromptIfReading();
    }

    private synchronized void dropFlash() {
        flash = null;
        if (flashExpiry != null) {
            flashExpiry.cancel(false);
            flashExpiry = null;
        }
    }

    private synchronized void clearFlash(AttributedString expected) {
        if (flash == expected) {
            flash = null;
            redrawPromptIfReading();
        }
    }

    /**
     * Swaps in a fresh prompt while the user may be typing; JLine keeps what they typed. Only
     * REDISPLAY: it compares the new prompt with what is on screen and rewrites what changed.
     * (REDRAW_LINE would make JLine forget what is on screen and draw a second copy below it.)
     */
    private void redrawPromptIfReading() {
        if (!reader.isReading() || !(reader instanceof LineReaderImpl impl)) {
            return; // the next readInput builds the prompt anyway
        }
        try {
            impl.setPrompt(buildPrompt());
            reader.callWidget(LineReader.REDISPLAY);
        } catch (IllegalStateException e) {
            // Enter was pressed in between, so reading stopped; the next prompt is built fresh.
        }
    }

    /**
     * The main input line. Once Enter is pressed, the prompt (flash line, divider, typed line) is
     * wiped, so it doesn't pile up on screen.
     *
     * <p>Returns null to quit: Ctrl+C on an empty line, Ctrl+D, or the end of piped input.
     * Ctrl+C with something typed just clears it, as in Claude Code.
     */
    public String readInput() {
        String prompt = startPrompt(new AttributedString(INPUT_MARKER, styleOf(Tone.MINE)));
        reader.setOpt(LineReader.Option.ERASE_LINE_ON_FINISH);
        try {
            String line = reader.readLine(prompt);
            dropFlash(); // whatever was flashing answered the previous line; the next one starts clean
            return line;
        } catch (UserInterruptException e) {
            return e.getPartialLine().isEmpty() ? null : "";
        } catch (EndOfFileException e) {
            return null;
        } finally {
            reader.unsetOpt(LineReader.Option.ERASE_LINE_ON_FINISH);
        }
    }

    /** A follow-up question, such as "Email: ". Null if cancelled with Ctrl+C or input ends. Not kept on screen. */
    public String readLine(String prompt) {
        return readAnswer(prompt, null);
    }

    /** Shows "*" for each character typed. Needs a real terminal (PowerShell, Windows Terminal, cmd). */
    public String readPassword(String prompt) {
        return readAnswer(prompt, PASSWORD_MASK);
    }

    /** Asks until the user types something; null if cancelled or input ends. */
    public String readRequired(String prompt) {
        String value;
        do {
            value = readLine(prompt);
        } while (value != null && value.isBlank());
        return value == null ? null : value.trim();
    }

    /**
     * The question takes the input line's place, under the same divider. Question and answer are
     * wiped once answered, so only the command's result stays on screen.
     */
    private String readAnswer(String question, Character mask) {
        String prompt = startPrompt(new AttributedString(question));
        reader.setOpt(LineReader.Option.ERASE_LINE_ON_FINISH);
        try {
            return reader.readLine(prompt, mask);
        } catch (UserInterruptException | EndOfFileException e) {
            return null;
        } finally {
            reader.unsetOpt(LineReader.Option.ERASE_LINE_ON_FINISH);
        }
    }

    /** Remembers what the input line starts with ("❯ " or a question), so a redraw keeps it. */
    private synchronized String startPrompt(AttributedString lineStart) {
        inputLineStart = lineStart;
        return buildPrompt();
    }

    /**
     * Flash line, notice lines, divider, then the input line ("❯ " or a question such as "Email: ").
     * The flash line is there even when blank, so a flash appearing or expiring never changes the
     * prompt's height and JLine only has to rewrite one line. Called with the lock held.
     */
    private String buildPrompt() {
        StringBuilder prompt = new StringBuilder(flash == null ? "" : flash.toAnsi(terminal)).append("\n");
        noticeLines().forEach(line -> prompt.append(line.toAnsi(terminal)).append("\n"));
        return escapePromptPattern(prompt
                + divider(statusLeft.get(), statusRight.get()).toAnsi(terminal) + "\n"
                + inputLineStart.toAnsi(terminal));
    }
    /** "── left ─────────── right ──" across the screen. */
    private AttributedString divider(String left, String right) {
        int width = screenWidth();
        String start = "── " + left + " ";
        String end = right.isEmpty() ? "──" : " " + right + " ──";
        int fill = Math.max(1, width - start.length() - end.length());
        return new AttributedString(start + "─".repeat(fill) + end, styleOf(Tone.MUTED));
    }

    /** JLine expands "%" codes in prompts; a chat called "100% done" must print as it is. */
    private static String escapePromptPattern(String prompt) {
        return prompt.replace("%", "%%");
    }

    private static AttributedStyle styleOf(Tone tone) {
        return switch (tone) {
            case PLAIN -> AttributedStyle.DEFAULT;
            case HEADING -> AttributedStyle.BOLD;
            case MINE -> AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
            case MUTED -> AttributedStyle.DEFAULT.faint();
            case NOTICE -> AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW);
            case ERROR -> AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
        };
    }

    /** Leaves the alternate screen, so the terminal shows what it showed before Cipherly started. */
    @Override
    public synchronized void close() {
        flashTimer.shutdownNow();
        if (fullScreen) {
            terminal.puts(Capability.exit_ca_mode);
            terminal.flush();
        }
        try {
            terminal.close();
        } catch (IOException e) {
            // Exiting anyway; nothing useful to do.
        }
    }
}
