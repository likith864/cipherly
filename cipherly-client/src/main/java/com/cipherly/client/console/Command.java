package com.cipherly.client.console;

/**
 * One slash command, such as {@code /open}.
 *
 * @param usage   how to type it, shown by /help, such as "/open <number>"
 * @param handler runs the command with everything typed after the name
 */
public record Command(String name, String usage, String description, Handler handler) {

    @FunctionalInterface
    public interface Handler {
        void run(String arguments);
    }
}
