package com.cipherly.client.console;

import static org.assertj.core.api.Assertions.assertThat;

import com.cipherly.common.PageResponse;
import com.cipherly.common.auth.RegisterResponse;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.conversation.MemberRole;
import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.common.message.ReceiptResponse;
import com.cipherly.common.user.UserSummary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** The /commands, end to end inside the client: typed line in, HTTP calls out, screen text checked. */
class ConsoleCommandsTest {

    private static final Instant NOW = Instant.parse("2026-12-27T15:30:00Z");
    private static final UserSummary RAHUL = new UserSummary(UUID.randomUUID(), "Rahul", "rahul");
    private static final UUID CHAT = UUID.randomUUID();
    private static final ConversationDetails DIRECT_CHAT = new ConversationDetails(CHAT, ConversationType.DIRECT,
            "Rahul", false, List.of(member(ConsoleTestKit.ME, MemberRole.MEMBER), member(RAHUL, MemberRole.MEMBER)), NOW);
    private static final ConversationDetails GROUP = new ConversationDetails(CHAT, ConversationType.GROUP,
            "Team", false, List.of(member(ConsoleTestKit.ME, MemberRole.ADMIN), member(RAHUL, MemberRole.MEMBER)), NOW);
    private static final String CHAT_LIST = "/api/conversations?page=0&size=50";
    private static final String HISTORY = "/api/conversations/" + CHAT + "/messages?size=20";

    private ConsoleTestKit kit = new ConsoleTestKit();

    @AfterEach
    void closeKit() {
        kit.close();
    }

    @Test
    void usersShowsAHeadingWithTheCountAndMarksYourself() {
        kit.loggedIn();
        kit.answer("GET", "/api/users/search?q=likith",
                List.of(ConsoleTestKit.ME, new UserSummary(UUID.randomUUID(), "Likith", "test012")));

        kit.type("/users likith");

        assertThat(kit.screen())
                .contains("People matching \"likith\" · 2 results")
                .contains("likith (Likith)  (you)")
                .contains("test012 (Likith)")
                .doesNotContain("test012 (Likith)  (you)");
    }

    @Test
    void openWorksStraightAfterLoginWithoutRunningChatsFirst() {
        kit.loggedIn();
        kit.answer("GET", CHAT_LIST, page(new ConversationSummary(CHAT, ConversationType.DIRECT, "Rahul", NOW)));
        kit.answer("GET", "/api/conversations/" + CHAT, DIRECT_CHAT);
        kit.answer("GET", HISTORY, List.of(message(42, 1, RAHUL, "did you push?")));

        kit.type("/open 1");

        assertThat(kit.screen()).contains("Rahul  (direct, 2 members)").contains("[#1]").contains("rahul: did you push?");
    }

    @Test
    void openingANumberPastTheEndSaysHowManyChatsThereAre() {
        kit.loggedIn();
        kit.answer("GET", CHAT_LIST, page(new ConversationSummary(CHAT, ConversationType.DIRECT, "Rahul", NOW)));

        kit.type("/open 5");

        assertThat(kit.screen()).contains("! No chat number 5. You have 1; /chats lists them");
    }

    @Test
    void replyLooksUpTheMessageByItsNumberInTheOpenChat() {
        openDirectChat();
        kit.answer("GET", "/api/conversations/" + CHAT + "/messages/3", message(42, 3, RAHUL, "lunch?"));
        kit.answer("POST", "/api/conversations/" + CHAT + "/messages", message(43, 4, ConsoleTestKit.ME, "yes"));

        kit.type("/reply [#3] yes");

        assertThat(kit.requests).anySatisfy(request -> assertThat(request)
                .startsWith("POST /api/conversations/" + CHAT + "/messages")
                .contains("\"replyToMessageId\":42"));
    }

    @Test
    void infoGroupsReceiptsReadThenDeliveredThenNotYet() {
        openDirectChat();
        kit.answer("GET", "/api/conversations/" + CHAT + "/messages/3", message(42, 3, ConsoleTestKit.ME, "standup?"));
        kit.answer("GET", "/api/messages/42/receipts", List.of(
                receipt("ravi", DeliveryStatus.READ), receipt("asha", DeliveryStatus.DELIVERED),
                receipt("kiran", DeliveryStatus.SENT)));

        kit.type("/info 3");

        String screen = kit.screen();
        assertThat(screen).contains("Who received [#3] · read by 1 of 3");
        assertThat(screen.indexOf("Read by")).isLessThan(screen.indexOf("ravi"));
        assertThat(screen.indexOf("ravi")).isLessThan(screen.indexOf("Delivered to"));
        assertThat(screen.indexOf("Delivered to")).isLessThan(screen.indexOf("asha"));
        assertThat(screen.indexOf("asha")).isLessThan(screen.indexOf("Not delivered yet"));
        assertThat(screen.indexOf("Not delivered yet")).isLessThan(screen.indexOf("kiran"));
    }

    @Test
    void clearWithAChatOpenRedrawsJustThatChat() {
        openDirectChat();

        kit.type("/clear");

        assertThat(kit.requestsMatching("GET " + HISTORY)).isEqualTo(2); // once to open, once to redraw
    }

    @Test
    void typingWithNoChatOpenSaysToOpenOneFirst() {
        kit.loggedIn();

        kit.type("hello");

        assertThat(kit.screen()).contains("! Open a chat first: /chats, then /open <number>");
        assertThat(kit.requestsMatching("POST")).isZero();
    }

    @Test
    void groupInfoListsMembersAndMarksAdmins() {
        kit.loggedIn();
        kit.session.open(GROUP);

        kit.type("/group info");

        assertThat(kit.screen()).contains("Team  (group, 2 members)").contains("likith (Likith)  [admin]")
                .contains("rahul (Rahul)").doesNotContain("rahul (Rahul)  [admin]");
    }

    @Test
    void groupCommandsNeedAGroupOpen() {
        openDirectChat();

        kit.type("/group info");

        assertThat(kit.screen()).contains("! The open chat is not a group");
    }

    @Test
    void registerSendsTheAnswersAndConfirms() {
        kit.close();
        kit = new ConsoleTestKit("Likith\nlikith\nlikith@test.com\nPassword123\n");
        kit.answer("POST", "/api/auth/register", new RegisterResponse("User registered successfully"));

        kit.type("/register");

        assertThat(kit.requests).anySatisfy(request -> assertThat(request)
                .startsWith("POST /api/auth/register").contains("\"email\":\"likith@test.com\""));
        assertThat(kit.screen()).contains("User registered successfully. Now /login");
    }

    @Test
    void registeringAUsedEmailShowsTheServersReason() {
        kit.close();
        kit = new ConsoleTestKit("Likith\nlikith\nlikith@test.com\nPassword123\n");
        kit.answer("POST", "/api/auth/register", 409,
                "{\"status\": 409, \"detail\": \"An account with this email already exists\"}");

        kit.type("/register");

        assertThat(kit.screen()).contains("! An account with this email already exists")
                .doesNotContain("registered successfully");
    }

    private void openDirectChat() {
        kit.loggedIn();
        kit.answer("GET", HISTORY, List.of());
        kit.answer("GET", CHAT_LIST, page(new ConversationSummary(CHAT, ConversationType.DIRECT, "Rahul", NOW)));
        kit.answer("GET", "/api/conversations/" + CHAT, DIRECT_CHAT);
        kit.type("/open 1");
    }

    private static MemberDetails member(UserSummary user, MemberRole role) {
        return new MemberDetails(user.id(), user.name(), user.username(), role);
    }

    private static MessageResponse message(long id, long number, UserSummary sender, String content) {
        return new MessageResponse(id, number, CHAT, UUID.randomUUID().toString(), sender.id(), sender.username(),
                MessageType.TEXT, content, null, null, NOW);
    }

    private static ReceiptResponse receipt(String username, DeliveryStatus status) {
        return new ReceiptResponse(UUID.randomUUID(), username, status, NOW);
    }

    private static PageResponse<ConversationSummary> page(ConversationSummary... chats) {
        return new PageResponse<>(List.of(chats), 0, 50, chats.length, 1);
    }
}
