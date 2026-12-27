package com.cipherly.server.realtime;

import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.handler.WebSocketHandlerDecoratorFactory;

/**
 * Closes each live connection when the access token that opened it expires. The token is only
 * checked at the handshake, so without this an open WebSocket would keep working after its token
 * ran out. The client sees close code 4401, gets fresh tokens and reconnects.
 */
@Component
public class TokenExpiryCloser implements WebSocketHandlerDecoratorFactory {

    /** 4000-4999 are free for applications; 4401 echoes HTTP 401. */
    public static final CloseStatus TOKEN_EXPIRED = new CloseStatus(4401, "Access token expired");

    private static final Logger log = LoggerFactory.getLogger(TokenExpiryCloser.class);
    private static final String TIMER_ATTRIBUTE = TokenExpiryCloser.class.getName() + ".timer";

    private final Clock clock;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "websocket-token-expiry");
        thread.setDaemon(true);
        return thread;
    });

    public TokenExpiryCloser(Clock clock) {
        this.clock = clock;
    }

    @Override
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                super.afterConnectionEstablished(session);
                expiryOf(session.getPrincipal()).ifPresent(expiresAt -> {
                    long delay = Math.max(0, Duration.between(clock.instant(), expiresAt).toMillis());
                    ScheduledFuture<?> closing = timer.schedule(() -> close(session), delay, TimeUnit.MILLISECONDS);
                    session.getAttributes().put(TIMER_ATTRIBUTE, closing);
                });
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
                if (session.getAttributes().remove(TIMER_ATTRIBUTE) instanceof ScheduledFuture<?> closing) {
                    closing.cancel(false); // closed some other way first
                }
                super.afterConnectionClosed(session, status);
            }
        };
    }

    private static Optional<Instant> expiryOf(Principal principal) {
        return principal instanceof JwtAuthenticationToken jwt
                ? Optional.ofNullable(jwt.getToken().getExpiresAt())
                : Optional.empty();
    }

    private static void close(WebSocketSession session) {
        try {
            if (session.isOpen()) {
                session.close(TOKEN_EXPIRED);
            }
        } catch (IOException e) {
            log.debug("Could not close expired WebSocket session {}", session.getId(), e);
        }
    }

    @PreDestroy
    void stop() {
        timer.shutdownNow();
    }
}
