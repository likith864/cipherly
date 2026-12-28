package com.cipherly.client.console;

import com.cipherly.client.api.ApiException;
import com.cipherly.client.api.AuthApi;
import com.cipherly.client.api.ConversationApi;
import com.cipherly.client.api.GroupApi;
import com.cipherly.client.api.HttpJsonClient;
import com.cipherly.client.api.KeysApi;
import com.cipherly.client.api.MessageApi;
import com.cipherly.client.api.ToDeviceApi;
import com.cipherly.client.api.UserApi;
import com.cipherly.client.realtime.ConnectionKeeper;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.client.secure.SecureMessaging;
import com.cipherly.common.user.UserSummary;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jline.terminal.impl.DumbTerminal;
import tools.jackson.databind.json.JsonMapper;

/**
 * The console's real command classes, wired as the app wires them, but talking to a fake server
 * (the JDK's HttpServer, answering only what a test sets up) and printing to an in-memory screen.
 */
final class ConsoleTestKit implements AutoCloseable {

    static final UserSummary ME = new UserSummary(UUID.fromString("2f51a7ec-3e23-468e-a3c0-17059745e1eb"),
            "Likith", "likith");

    private record Answer(int status, String body) {
    }

    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    /** Every request the fake server saw: "POST /api/auth/register {...json...}". */
    final List<String> requests = new CopyOnWriteArrayList<>();
    private final ByteArrayOutputStream screen = new ByteArrayOutputStream();
    private final HttpServer server;
    private final JsonMapper json;
    private final ConsoleIO io;
    private final CommandRegistry commands = new CommandRegistry();
    private final ChatCommands chatCommands;
    final Session session = new Session();
    final SecureMessaging secure;

    /** @param typed what the user types when a command asks questions, one answer per line */
    ConsoleTestKit(String typed) {
        server = startFakeServer();
        URI serverUrl = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        HttpJsonClient http = new HttpJsonClient(serverUrl);
        json = http.jsonMapper();
        io = new ConsoleIO(memoryTerminal(typed));

        UserApi userApi = new UserApi(http);
        ConversationApi conversationApi = new ConversationApi(http);
        MessageApi messageApi = new MessageApi(http);
        RealtimeConnection realtime = new RealtimeConnection(serverUrl, json); // never connected: sends go over HTTP
        MessageFormatter formatter = new MessageFormatter();
        secure = new SecureMessaging(new KeysApi(http), new ToDeviceApi(http), json, temporaryFolder(), 1_000);
        LiveUpdates liveUpdates = new LiveUpdates(io, session, formatter, realtime, conversationApi, messageApi,
                secure);

        chatCommands = new ChatCommands(io, session, userApi, conversationApi, messageApi, realtime, formatter,
                secure);
        chatCommands.registerInto(commands);
        new GroupCommands(io, session, userApi, new GroupApi(http), chatCommands, formatter).registerInto(commands);
        new AccountCommands(io, session, http, new AuthApi(http), userApi, realtime,
                new ConnectionKeeper(realtime, http), liveUpdates, secure).registerInto(commands);
        new ConsoleApp(io, session, commands, chatCommands, realtime); // adds /help, /clear and /quit; not run
    }

    ConsoleTestKit() {
        this("");
    }

    /** The fake server answers this request with this object as JSON (200). */
    void answer(String method, String pathAndQuery, Object body) {
        answer(method, pathAndQuery, 200, json.writeValueAsString(body));
    }

    void answer(String method, String pathAndQuery, int status, String jsonBody) {
        answers.put(method + " " + pathAndQuery, new Answer(status, jsonBody));
    }

    void loggedIn() {
        session.start(ME);
    }

    /** Logged in with encryption keys made and published, as /login does on a new device. */
    void loggedInWithKeys() {
        answer("PUT", "/api/keys/me", 200, "{}");
        secure.unlock(ME.id(), "Password123");
        session.start(ME);
    }

    /** Types one line, as the main loop would handle it: a /command, or text for the open chat. */
    void type(String line) {
        try {
            if (line.startsWith("/")) {
                String[] parts = line.substring(1).split("\\s+", 2);
                commands.find(parts[0]).orElseThrow().handler().run(parts.length > 1 ? parts[1] : "");
            } else {
                chatCommands.sendText(line);
            }
        } catch (UsageException | ApiException | IllegalStateException e) {
            io.error(e.getMessage()); // what ConsoleApp does
        }
    }

    /** What is on screen, without colour codes. */
    String screen() {
        return screen.toString(StandardCharsets.UTF_8).replaceAll("\u001B\\[[;?0-9]*[a-zA-Z]", "");
    }

    long requestsMatching(String prefix) {
        return requests.stream().filter(request -> request.startsWith(prefix)).count();
    }

    @Override
    public void close() {
        io.close();
        server.stop(0);
    }

    private static Path temporaryFolder() {
        try {
            Path folder = Files.createTempDirectory("cipherly-keys");
            folder.toFile().deleteOnExit();
            return folder;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private DumbTerminal memoryTerminal(String typed) {
        try {
            return new DumbTerminal("test", "dumb", new ByteArrayInputStream(typed.getBytes(StandardCharsets.UTF_8)),
                    screen, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private HttpServer startFakeServer() {
        try {
            HttpServer fake = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            fake.createContext("/", exchange -> {
                String key = exchange.getRequestMethod() + " " + exchange.getRequestURI();
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                requests.add(body.isEmpty() ? key : key + " " + body);
                Answer answer = answers.getOrDefault(key,
                        new Answer(404, "{\"detail\": \"The fake server has no answer for " + key + "\"}"));
                byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(answer.status(), bytes.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(bytes);
                }
            });
            fake.start();
            return fake;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
