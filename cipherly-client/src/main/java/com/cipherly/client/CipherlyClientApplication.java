package com.cipherly.client;

import com.cipherly.client.api.ApiException;
import com.cipherly.client.api.AuthApi;
import com.cipherly.client.api.ConversationApi;
import com.cipherly.client.api.GroupApi;
import com.cipherly.client.api.HttpJsonClient;
import com.cipherly.client.api.KeysApi;
import com.cipherly.client.api.MessageApi;
import com.cipherly.client.api.ToDeviceApi;
import com.cipherly.client.api.UserApi;
import com.cipherly.client.console.AccountCommands;
import com.cipherly.client.console.ChatCommands;
import com.cipherly.client.console.CommandRegistry;
import com.cipherly.client.console.ConsoleApp;
import com.cipherly.client.console.ConsoleIO;
import com.cipherly.client.console.GroupCommands;
import com.cipherly.client.console.LiveUpdates;
import com.cipherly.client.console.MessageFormatter;
import com.cipherly.client.console.Session;
import com.cipherly.client.realtime.ConnectionKeeper;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.client.secure.KeyFile;
import com.cipherly.client.secure.SecureMessaging;
import java.net.URI;
import java.nio.file.Path;

/**
 * Builds the client's objects and starts the console. This is the only place that uses "new" on
 * the app's own classes: the same job Spring does for the server, done by hand.
 */
public final class CipherlyClientApplication {

    private static final String DEFAULT_SERVER_URL = "http://127.0.0.1:8080";

    private CipherlyClientApplication() {
    }

    public static void main(String[] args) {
        URI serverUrl = URI.create(System.getenv().getOrDefault("CIPHERLY_SERVER_URL", DEFAULT_SERVER_URL));
        ConsoleIO io = new ConsoleIO();
        HttpJsonClient http = new HttpJsonClient(serverUrl);
        AuthApi authApi = new AuthApi(http);

        if (!serverIsUp(authApi, io)) {
            io.close();
            System.exit(1);
        }

        Session session = new Session();
        SecureMessaging secure = new SecureMessaging(new KeysApi(http), new ToDeviceApi(http), http.jsonMapper(),
                keyDirectory(), KeyFile.DEFAULT_ITERATIONS);
        MessageFormatter formatter = new MessageFormatter();
        UserApi userApi = new UserApi(http);
        ConversationApi conversationApi = new ConversationApi(http);
        MessageApi messageApi = new MessageApi(http);
        RealtimeConnection realtime = new RealtimeConnection(serverUrl, http.jsonMapper());
        ConnectionKeeper keeper = new ConnectionKeeper(realtime, http);
        LiveUpdates liveUpdates = new LiveUpdates(io, session, formatter, realtime, conversationApi, messageApi,
                secure);

        CommandRegistry commands = new CommandRegistry();
        ChatCommands chatCommands = new ChatCommands(io, session, userApi, conversationApi, messageApi, realtime,
                formatter, secure);
        new AccountCommands(io, session, http, authApi, userApi, realtime, keeper, liveUpdates, secure)
                .registerInto(commands);
        chatCommands.registerInto(commands);
        new GroupCommands(io, session, userApi, new GroupApi(http), chatCommands, formatter).registerInto(commands);

        new ConsoleApp(io, session, commands, chatCommands, realtime).run();
        keeper.stop();
        io.close(); // gives the console window back its normal settings
        System.exit(0);
    }

    /** Where each user's encrypted keys file lives: CIPHERLY_HOME, or .cipherly in the home folder. */
    private static Path keyDirectory() {
        String configured = System.getenv("CIPHERLY_HOME");
        return configured != null && !configured.isBlank()
                ? Path.of(configured)
                : Path.of(System.getProperty("user.home"), ".cipherly");
    }

    private static boolean serverIsUp(AuthApi authApi, ConsoleIO io) {
        try {
            boolean databaseUp = authApi.status().databaseAvailable();
            if (!databaseUp) {
                io.error("The server is running, but its database is not available.");
            }
            return databaseUp;
        } catch (ApiException e) {
            io.error(e.getMessage());
            return false;
        }
    }
}
