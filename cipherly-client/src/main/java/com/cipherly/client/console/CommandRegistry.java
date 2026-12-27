package com.cipherly.client.console;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** All slash commands by name. Adding a command means registering it; the main loop never changes. */
public final class CommandRegistry {

    private final Map<String, Command> commands = new LinkedHashMap<>();

    public void register(String name, String usage, String description, Command.Handler handler) {
        commands.put(name, new Command(name, usage, description, handler));
    }

    public Optional<Command> find(String name) {
        return Optional.ofNullable(commands.get(name));
    }

    public Collection<Command> all() {
        return commands.values();
    }
}
