package com.cipherly.client.console;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InboxTest {

    private static final Duration SHOWN_FOR = Duration.ofSeconds(15);
    private static final UUID GROUP = UUID.randomUUID();
    private static final UUID RAHUL = UUID.randomUUID();

    /** A clock the test moves by hand, so time-based behaviour needs no sleeping. */
    private static final class ManualClock extends Clock {
        private Instant now = Instant.parse("2026-12-27T15:00:00Z");

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }

    private final ManualClock clock = new ManualClock();
    private final Inbox inbox = new Inbox(clock);

    @Test
    void listsOneLinePerChatWithTheNewestChatFirst() {
        inbox.add(GROUP, "NewGroup1 › test: hoho");
        inbox.add(RAHUL, "Rahul › rahul: you there?");

        assertThat(inbox.listedChats()).containsExactly("Rahul › rahul: you there?", "NewGroup1 › test: hoho");
    }

    @Test
    void aNewMessageMovesItsChatToTheTopAndCountsIt() {
        inbox.add(GROUP, "NewGroup1 › test: hoho");
        inbox.add(RAHUL, "Rahul › rahul: you there?");
        inbox.add(GROUP, "NewGroup1 › test: anyone?");

        assertThat(inbox.listedChats())
                .containsExactly("NewGroup1 › test: anyone?  (2 new)", "Rahul › rahul: you there?");
    }

    @Test
    void openingAChatRemovesIt() {
        inbox.add(GROUP, "NewGroup1 › test: hoho");
        inbox.markRead(GROUP);

        assertThat(inbox.listedChats()).isEmpty();
    }

    @Test
    void listsAtMostFiveChats() {
        for (int i = 1; i <= 7; i++) {
            inbox.add(UUID.randomUUID(), "chat " + i);
        }

        assertThat(inbox.listedChats()).containsExactly("chat 7", "chat 6", "chat 5", "chat 4", "chat 3");
    }

    @Test
    void insideAChatTheNewestArrivalShowsWithHowManyOthersAreUnread() {
        inbox.add(RAHUL, "Rahul › rahul: you there?");
        inbox.add(GROUP, "NewGroup1 › test: hoho");
        inbox.add(GROUP, "NewGroup1 › test: anyone?");

        assertThat(inbox.latestArrival(SHOWN_FOR)).contains("New message in NewGroup1 › test: anyone?  (+2 more)");
    }

    @Test
    void theNewArrivalLineGoesAfterFifteenSecondsButTheChatStaysUnread() {
        inbox.add(GROUP, "NewGroup1 › test: hoho");
        clock.advance(Duration.ofSeconds(16));

        assertThat(inbox.latestArrival(SHOWN_FOR)).isEmpty();
        assertThat(inbox.listedChats()).containsExactly("NewGroup1 › test: hoho");
    }
}
