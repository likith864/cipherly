package com.cipherly.client.realtime;

import com.cipherly.common.conversation.MembershipEvent;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Keeps the live link up while logged in, so nobody has to /login again:
 * <ul>
 *   <li>A minute before the access token expires, it gets fresh tokens and reconnects. (The server
 *       closes a connection once its token expires.)</li>
 *   <li>If the link drops (server restart, network), it retries after 2, 5, 10, then every 30 seconds,
 *       with fresh tokens each time.</li>
 *   <li>If the refresh token is refused, the session is over: it stops and says so.</li>
 * </ul>
 * Timers run on one background thread; the methods are synchronized so a retry and a /logout can't cross.
 */
public final class ConnectionKeeper {

    static final Duration RENEW_BEFORE_EXPIRY = Duration.ofMinutes(1);
    static final List<Duration> RETRY_DELAYS =
            List.of(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10), Duration.ofSeconds(30));

    private final LiveChannel channel;
    private final TokenSource tokens;
    private final Clock clock;
    private final Duration renewBeforeExpiry;
    private final List<Duration> retryDelays;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "live-connection");
        thread.setDaemon(true); // never keeps the app running after /quit
        return thread;
    });

    private RealtimeListener listener;
    private boolean running;
    private int failedAttempts;
    private ScheduledFuture<?> nextStep;

    public ConnectionKeeper(LiveChannel channel, TokenSource tokens) {
        this(channel, tokens, Clock.systemUTC(), RENEW_BEFORE_EXPIRY, RETRY_DELAYS);
    }

    /** For tests: short delays instead of minutes. */
    ConnectionKeeper(LiveChannel channel, TokenSource tokens, Clock clock, Duration renewBeforeExpiry,
                     List<Duration> retryDelays) {
        this.channel = channel;
        this.tokens = tokens;
        this.clock = clock;
        this.renewBeforeExpiry = renewBeforeExpiry;
        this.retryDelays = List.copyOf(retryDelays);
    }

    /** Connects now. Throws if that fails, so /login can say why. */
    public synchronized void start(String accessToken, RealtimeListener listener) {
        cancelNextStep();
        this.listener = listener;
        channel.connect(accessToken, watching(listener));
        running = true;
        failedAttempts = 0;
        scheduleRenewal();
    }

    /** At /logout and /quit: closes the link and cancels every timer. */
    public synchronized void stop() {
        running = false;
        cancelNextStep();
        channel.disconnect();
    }

    /** Passes everything through, but also starts retrying when the link drops. */
    private RealtimeListener watching(RealtimeListener target) {
        return new RealtimeListener() {
            @Override
            public void onMessage(MessageResponse message) {
                target.onMessage(message);
            }

            @Override
            public void onReceipt(ReceiptUpdate update) {
                target.onReceipt(update);
            }

            @Override
            public void onError(RealtimeError error) {
                target.onError(error);
            }

            @Override
            public void onKeyShare(ToDeviceMessage share) {
                target.onKeyShare(share);
            }

            @Override
            public void onMembershipChanged(MembershipEvent event) {
                target.onMembershipChanged(event);
            }

            @Override
            public void onDisconnected() {
                target.onDisconnected();
                dropped();
            }
        };
    }

    private synchronized void dropped() {
        if (running) {
            cancelNextStep();
            scheduleRetry();
        }
    }

    private synchronized void renewBeforeExpiry() {
        if (running) {
            channel.disconnect(); // on purpose, so it isn't reported as a drop
            reconnect(false);
        }
    }

    private synchronized void retry() {
        if (running) {
            reconnect(true);
        }
    }

    /** Fresh tokens, then a new link. {@code afterDrop}: tell the listener, so it can catch up. */
    private void reconnect(boolean afterDrop) {
        String accessToken;
        try {
            accessToken = tokens.renewAccessToken();
        } catch (RuntimeException serverUnreachable) {
            scheduleRetry();
            return;
        }
        if (accessToken == null) {
            running = false;
            listener.onSessionEnded();
            return;
        }
        try {
            channel.connect(accessToken, watching(listener));
        } catch (RuntimeException refused) {
            scheduleRetry();
            return;
        }
        failedAttempts = 0;
        if (afterDrop) {
            listener.onReconnected();
        }
        scheduleRenewal();
    }

    private void scheduleRetry() {
        Duration delay = retryDelays.get(Math.min(failedAttempts, retryDelays.size() - 1));
        failedAttempts++;
        nextStep = timer.schedule(this::retry, delay.toMillis(), TimeUnit.MILLISECONDS);
    }

    private void scheduleRenewal() {
        Instant expiresAt = tokens.accessTokenExpiresAt();
        if (expiresAt == null) {
            return;
        }
        long delay = Math.max(0, Duration.between(clock.instant(), expiresAt.minus(renewBeforeExpiry)).toMillis());
        nextStep = timer.schedule(this::renewBeforeExpiry, delay, TimeUnit.MILLISECONDS);
    }

    private void cancelNextStep() {
        if (nextStep != null) {
            nextStep.cancel(false);
            nextStep = null;
        }
    }
}
