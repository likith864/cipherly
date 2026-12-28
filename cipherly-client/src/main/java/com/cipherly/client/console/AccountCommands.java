package com.cipherly.client.console;

import com.cipherly.client.api.ApiException;
import com.cipherly.client.api.AuthApi;
import com.cipherly.client.api.HttpJsonClient;
import com.cipherly.client.api.UserApi;
import com.cipherly.client.crypto.CryptoException;
import com.cipherly.client.realtime.ConnectionKeeper;
import com.cipherly.client.realtime.RealtimeConnection;
import com.cipherly.client.secure.SecureMessaging;
import com.cipherly.common.auth.LoginRequest;
import com.cipherly.common.auth.LoginResponse;
import com.cipherly.common.auth.RegisterRequest;
import com.cipherly.common.user.UserSummary;

/** /register, /login, /logout and /whoami. */
public final class AccountCommands {

    private final ConsoleIO io;
    private final Session session;
    private final HttpJsonClient http;
    private final AuthApi authApi;
    private final UserApi userApi;
    private final RealtimeConnection realtime;
    private final ConnectionKeeper keeper;
    private final LiveUpdates liveUpdates;
    private final SecureMessaging secure;

    public AccountCommands(ConsoleIO io, Session session, HttpJsonClient http, AuthApi authApi, UserApi userApi,
                           RealtimeConnection realtime, ConnectionKeeper keeper, LiveUpdates liveUpdates,
                           SecureMessaging secure) {
        this.io = io;
        this.session = session;
        this.http = http;
        this.authApi = authApi;
        this.userApi = userApi;
        this.realtime = realtime;
        this.keeper = keeper;
        this.liveUpdates = liveUpdates;
        this.secure = secure;
    }

    public void registerInto(CommandRegistry registry) {
        registry.register("register", "/register", "Create an account", arguments -> register());
        registry.register("login", "/login", "Log in and go online", arguments -> login());
        registry.register("logout", "/logout", "Go offline and log out", arguments -> logout());
        registry.register("whoami", "/whoami", "Show who is logged in", arguments -> whoAmI());
    }

    private void register() {
        String name = io.readRequired("Name: ");
        String username = io.readRequired("Username (3-30 letters, digits or _): ");
        String email = io.readRequired("Email: ");
        String password = io.readPassword("Password (at least 8 characters): ");
        if (name == null || username == null || email == null || password == null) {
            return;
        }
        io.confirm(authApi.register(new RegisterRequest(name, username, email, password)).message()
                + ". Now /login");
    }

    private void login() {
        if (session.isLoggedIn()) {
            logout();
        }
        String email = io.readRequired("Email: ");
        String password = io.readPassword("Password: ");
        if (email == null || password == null) {
            return;
        }
        LoginResponse tokens = authApi.login(new LoginRequest(email, password));
        http.useTokens(tokens);
        UserSummary me = userApi.me();
        unlockKeys(me, password);
        session.start(me);
        keeper.start(tokens.accessToken(), liveUpdates);
        io.confirm("Logged in as " + me.username() + ". Try /chats or /help");
        liveUpdates.catchUp();
    }

    /** Revokes the refresh token on the server too; logging out locally still works if that fails. */
    private void logout() {
        keeper.stop();
        String refreshToken = http.refreshToken();
        if (refreshToken != null) {
            try {
                authApi.logout(refreshToken);
            } catch (ApiException e) {
                // Offline or already revoked: the token is forgotten below either way.
            }
        }
        http.clearTokens();
        secure.lock();
        session.end();
        io.confirm("Logged out.");
    }

    /**
     * The same password that logged in opens this device's encryption keys (or creates them the
     * first time). If they can't be opened, the login is undone rather than left half-working.
     */
    private void unlockKeys(UserSummary me, String password) {
        io.flash("Unlocking your encryption keys...", ConsoleIO.Tone.MUTED);
        try {
            secure.unlock(me.id(), password);
        } catch (CryptoException | ApiException e) {
            http.clearTokens();
            throw new UsageException("Logged in, but could not unlock your encryption keys: " + e.getMessage());
        }
    }

    private void whoAmI() {
        UserSummary me = session.requireLoggedIn();
        io.confirm(me.name() + " (" + me.username() + ")" + (realtime.isConnected() ? ", online" : ", offline"));
    }
}
