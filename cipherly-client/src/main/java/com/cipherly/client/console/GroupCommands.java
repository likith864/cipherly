package com.cipherly.client.console;

import com.cipherly.client.api.GroupApi;
import com.cipherly.client.api.UserApi;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.conversation.MemberRole;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** /group and its sub-commands. Everything except "create" works on the open group chat. */
public final class GroupCommands {

    private static final String USAGE = "/group create|add|remove|promote|demote|adminsonly|leave|info";

    private final ConsoleIO io;
    private final Session session;
    private final UserApi userApi;
    private final GroupApi groupApi;
    private final ChatCommands chatCommands;
    private final MessageFormatter formatter;
    private final Map<String, Consumer<String>> subCommands = Map.of(
            "create", this::create,
            "add", this::add,
            "remove", this::remove,
            "promote", username -> changeRole(username, MemberRole.ADMIN),
            "demote", username -> changeRole(username, MemberRole.MEMBER),
            "adminsonly", this::adminsOnly,
            "leave", arguments -> leave(),
            "info", arguments -> info());

    public GroupCommands(ConsoleIO io, Session session, UserApi userApi, GroupApi groupApi,
                         ChatCommands chatCommands, MessageFormatter formatter) {
        this.io = io;
        this.session = session;
        this.userApi = userApi;
        this.groupApi = groupApi;
        this.chatCommands = chatCommands;
        this.formatter = formatter;
    }

    public void registerInto(CommandRegistry registry) {
        registry.register("group", USAGE, """
                Manage groups:
                      create <name>            new group, you are its admin
                      add <username...>        add people (admins)
                      remove <username>        remove someone (admins)
                      promote|demote <username> change someone's role (admins)
                      adminsonly on|off        only admins can post (admins)
                      leave                    leave the open group
                      info                     members and settings""", this::run);
    }

    private void run(String arguments) {
        session.requireLoggedIn();
        String[] parts = arguments == null ? new String[0] : arguments.trim().split("\\s+", 2);
        Consumer<String> subCommand = parts.length == 0 ? null : subCommands.get(parts[0].toLowerCase());
        if (subCommand == null) {
            throw new UsageException("Usage: " + USAGE);
        }
        subCommand.accept(parts.length > 1 ? parts[1].trim() : "");
    }

    private void create(String name) {
        if (name.isBlank()) {
            throw new UsageException("Usage: /group create <name>");
        }
        chatCommands.open(groupApi.create(name, List.of()));
        io.confirm("Group created. Add people with /group add <username...>");
    }

    private void add(String usernames) {
        ConversationDetails group = requireOpenGroup();
        if (usernames.isBlank()) {
            throw new UsageException("Usage: /group add <username...>");
        }
        List<UUID> userIds = Arrays.stream(usernames.split("\\s+"))
                .map(username -> userApi.findByUsername(username)
                        .orElseThrow(() -> new UsageException("No user named " + username)).id())
                .toList();
        showMembers(groupApi.addMembers(group.id(), userIds));
    }

    private void remove(String username) {
        ConversationDetails group = requireOpenGroup();
        groupApi.removeMember(group.id(), memberNamed(username).userId());
        io.confirm("Removed " + username + ".");
    }

    private void changeRole(String username, MemberRole role) {
        ConversationDetails group = requireOpenGroup();
        showMembers(groupApi.changeRole(group.id(), memberNamed(username).userId(), role));
    }

    private void adminsOnly(String onOrOff) {
        ConversationDetails group = requireOpenGroup();
        boolean on = switch (onOrOff.toLowerCase()) {
            case "on" -> true;
            case "off" -> false;
            default -> throw new UsageException("Usage: /group adminsonly on|off");
        };
        showMembers(groupApi.setAdminsOnly(group.id(), on));
    }

    private void leave() {
        ConversationDetails group = requireOpenGroup();
        groupApi.leave(group.id());
        session.closeChat();
        io.confirm("You left " + group.title() + ".");
    }

    private void info() {
        showMembers(requireOpenGroup());
    }

    private void showMembers(ConversationDetails group) {
        session.open(group);
        io.heading(formatter.chatHeader(group));
        group.members().forEach(member -> io.println(formatter.member(member)));
    }

    private ConversationDetails requireOpenGroup() {
        ConversationDetails chat = session.requireOpenChat();
        if (chat.members() == null || chat.type().name().endsWith("DIRECT")) {
            throw new UsageException("The open chat is not a group");
        }
        return chat;
    }

    private MemberDetails memberNamed(String username) {
        if (username.isBlank()) {
            throw new UsageException("Give a username, such as /group remove rahul");
        }
        return session.memberNamed(username)
                .orElseThrow(() -> new UsageException(username + " is not in this group. See /group info"));
    }
}
