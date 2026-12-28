package com.cipherly.client.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.cipherly.common.conversation.MembershipChange;
import com.cipherly.common.conversation.MembershipEvent;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptUpdate;
import com.cipherly.common.realtime.RealtimeError;
import com.cipherly.common.todevice.ToDeviceMessage;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Short delays (milliseconds instead of seconds) and fakes instead of a server. */
class ConnectionKeeperTest {

    private static final List<Duration> FAST_RETRIES = List.of(Duration.ofMillis(20), Duration.ofMillis(40));

    /** Records each connect; can be told to refuse the next few, and can simulate a drop. */
    private static final class FakeChannel implements LiveChannel {
        final List<String> tokensUsed = new CopyOnWriteArrayList<>();
        final AtomicInteger refusalsLeft = new AtomicInteger();
        volatile RealtimeListener current;

        @Override
        public void connect(String accessToken, RealtimeListener listener) {
            if (refusalsLeft.getAndDecrement() > 0) {
                throw new IllegalStateException("Cannot open the live connection");
            }
            tokensUsed.add(accessToken);
            current = listener;
        }

        @Override
        public void disconnect() {
            current = null;
        }

        void drop() {
            RealtimeListener listener = current;
            current = null;
            listener.onDisconnected();
        }
    }

    /** Hands out "token-1", "token-2"... or refuses once the session is over. */
    private static final class FakeTokens implements TokenSource {
        final AtomicInteger issued = new AtomicInteger(1);
        volatile boolean refused;
        volatile Instant expiresAt;

        @Override
        public String renewAccessToken() {
            return refused ? null : "token-" + issued.incrementAndGet();
        }

        @Override
        public Instant accessTokenExpiresAt() {
            return expiresAt;
        }
    }

    /** Counts what the console would be told. */
    private static final class RecordingListener implements RealtimeListener {
        final AtomicInteger disconnected = new AtomicInteger();
        final AtomicInteger reconnected = new AtomicInteger();
        final AtomicInteger sessionEnded = new AtomicInteger();
        final List<Object> received = new CopyOnWriteArrayList<>();

        @Override
        public void onMessage(MessageResponse message) {
            received.add(message);
        }

        @Override
        public void onReceipt(ReceiptUpdate update) {
        }

        @Override
        public void onError(RealtimeError error) {
        }

        @Override
        public void onKeyShare(ToDeviceMessage share) {
            received.add(share);
        }

        @Override
        public void onMembershipChanged(MembershipEvent event) {
            received.add(event);
        }

        @Override
        public void onDisconnected() {
            disconnected.incrementAndGet();
        }

        @Override
        public void onReconnected() {
            reconnected.incrementAndGet();
        }

        @Override
        public void onSessionEnded() {
            sessionEnded.incrementAndGet();
        }
    }

    private final FakeChannel channel = new FakeChannel();
    private final FakeTokens tokens = new FakeTokens();
    private final RecordingListener listener = new RecordingListener();
    private final ConnectionKeeper keeper =
            new ConnectionKeeper(channel, tokens, Clock.systemUTC(), Duration.ofMillis(100), FAST_RETRIES);

    @AfterEach
    void stopKeeper() {
        keeper.stop();
    }

    @Test
    void afterADropItReconnectsWithAFreshTokenAndSaysSo() throws InterruptedException {
        keeper.start("token-1", listener);

        channel.drop();

        awaitTrue(() -> listener.reconnected.get() == 1);
        assertThat(listener.disconnected).hasValue(1);
        assertThat(channel.tokensUsed).containsExactly("token-1", "token-2");
    }

    @Test
    void keepsRetryingWhileTheServerRefuses() throws InterruptedException {
        keeper.start("token-1", listener);
        channel.refusalsLeft.set(3);

        channel.drop();

        awaitTrue(() -> listener.reconnected.get() == 1);
        assertThat(channel.tokensUsed).hasSize(2); // three refused attempts, then one that worked
    }

    @Test
    void renewsBeforeTheTokenExpiresWithoutReportingADrop() throws InterruptedException {
        tokens.expiresAt = Instant.now().plusMillis(150); // renews 100 ms before: in about 50 ms

        keeper.start("token-1", listener);

        awaitTrue(() -> channel.tokensUsed.size() >= 2);
        assertThat(channel.tokensUsed.get(1)).isEqualTo("token-2");
        assertThat(listener.disconnected).hasValue(0);
        assertThat(listener.reconnected).hasValue(0);
    }

    @Test
    void stopsWhenTheRefreshTokenIsRefused() throws InterruptedException {
        keeper.start("token-1", listener);
        tokens.refused = true;

        channel.drop();

        awaitTrue(() -> listener.sessionEnded.get() == 1);
        Thread.sleep(150); // longer than every retry delay
        assertThat(channel.tokensUsed).containsExactly("token-1");
    }

    @Test
    void afterStopADropIsNotRetried() throws InterruptedException {
        keeper.start("token-1", listener);
        RealtimeListener oldConnection = channel.current;
        keeper.stop();

        oldConnection.onDisconnected();

        Thread.sleep(150);
        assertThat(channel.tokensUsed).containsExactly("token-1");
    }

    /** The bug this caught: key shares and membership events stopped at the wrapper, so secure chats showed "waiting for the key". */
    @Test
    void everythingThatArrivesIsPassedOnToTheConsole() {
        keeper.start("token-1", listener);
        ToDeviceMessage share = new ToDeviceMessage(1, UUID.randomUUID(), UUID.randomUUID(), "c2hhcmU=", Instant.now());
        MembershipEvent event = new MembershipEvent(UUID.randomUUID(), List.of(UUID.randomUUID()), MembershipChange.LEFT);

        channel.current.onKeyShare(share);
        channel.current.onMembershipChanged(event);

        assertThat(listener.received).containsExactly(share, event);
    }

    @Test
    void aFailedFirstConnectIsReportedToTheCaller() {
        channel.refusalsLeft.set(1);

        assertThatThrownBy(() -> keeper.start("token-1", listener))
                .hasMessage("Cannot open the live connection");
    }

    private static void awaitTrue(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(3).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("Condition not met within 3 seconds");
            }
            Thread.sleep(10);
        }
    }
}
