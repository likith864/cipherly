package com.cipherly.client.console;

import static org.assertj.core.api.Assertions.assertThat;

import com.cipherly.client.crypto.DeviceKeys;
import com.cipherly.common.PageResponse;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationSummary;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.conversation.MemberRole;
import com.cipherly.common.keys.UserKeysResponse;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.MessageType;
import com.cipherly.common.user.UserSummary;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Secure chats from the console's side: what goes to the server, and what the screen shows. */
class SecureChatConsoleTest {

    private static final Instant NOW = Instant.parse("2026-12-27T15:30:00Z");
    private static final UserSummary RAHUL = new UserSummary(UUID.randomUUID(), "Rahul", "rahul");
    private static final UUID CHAT = UUID.randomUUID();
    private static final ConversationDetails SECURE_CHAT = new ConversationDetails(CHAT, ConversationType.SECURE_DIRECT,
            "Rahul", false, List.of(member(ConsoleTestKit.ME), member(RAHUL)), NOW);
    private static final String MESSAGES = "/api/conversations/" + CHAT + "/messages";

    private final ConsoleTestKit kit = new ConsoleTestKit();

    @AfterEach
    void closeKit() {
        kit.close();
    }

    @Test
    void loggingInOnANewDevicePublishesItsPublicKeys() {
        kit.loggedInWithKeys();

        assertThat(kit.requestsMatching("PUT /api/keys/me {\"identityKey\":")).isEqualTo(1);
    }

    @Test
    void whatYouTypeInASecureChatNeverReachesTheServer() {
        kit.loggedInWithKeys();
        DeviceKeys rahulsKeys = DeviceKeys.generate();
        kit.answer("GET", "/api/keys/" + RAHUL.id(),
                new UserKeysResponse(RAHUL.id(), rahulsKeys.identityPublicKey(), rahulsKeys.signingPublicKey()));
        kit.answer("POST", "/api/to-device", 202, "");
        kit.answer("POST", MESSAGES, encrypted(7, "unused-session"));
        openSecureChat(List.of());

        kit.type("meet at 6 near the gate");

        assertThat(kit.requests).noneMatch(request -> request.contains("meet at 6"));
        assertThat(kit.requestsMatching("POST " + MESSAGES + " {")).isEqualTo(1);
        assertThat(kit.requests).anyMatch(request -> request.startsWith("POST " + MESSAGES)
                && request.contains("\"type\":\"ENCRYPTED\"") && request.contains("\"ciphertext\":"));
        // Rahul's key share goes out before the message it unlocks.
        assertThat(indexOf("POST /api/to-device")).isLessThan(indexOf("POST " + MESSAGES));
    }

    @Test
    void theKeyIsSharedWithTheFirstMessageOnly() {
        kit.loggedInWithKeys();
        DeviceKeys rahulsKeys = DeviceKeys.generate();
        kit.answer("GET", "/api/keys/" + RAHUL.id(),
                new UserKeysResponse(RAHUL.id(), rahulsKeys.identityPublicKey(), rahulsKeys.signingPublicKey()));
        kit.answer("POST", "/api/to-device", 202, "");
        kit.answer("POST", MESSAGES, encrypted(7, "unused-session"));
        openSecureChat(List.of());

        kit.type("one");
        kit.type("two");

        assertThat(kit.requestsMatching("POST /api/to-device")).isEqualTo(1);
    }

    @Test
    void aMessageWhoseKeyHasNotArrivedSaysSoInsteadOfShowingGibberish() {
        kit.loggedInWithKeys();

        openSecureChat(List.of(encrypted(1, "a-session-we-have-no-key-for")));

        assertThat(kit.screen().replaceAll("\\s+", " ")) // the test terminal is narrow, so it wraps
                .contains("[waiting for the key to this message]");
    }

    private void openSecureChat(List<MessageResponse> history) {
        kit.answer("GET", MESSAGES + "?size=20", history);
        kit.answer("GET", "/api/conversations?page=0&size=50",
                new PageResponse<>(List.of(new ConversationSummary(CHAT, ConversationType.SECURE_DIRECT, "Rahul", NOW)),
                        0, 50, 1, 1));
        kit.answer("GET", "/api/conversations/" + CHAT, SECURE_CHAT);
        kit.type("/open 1");
    }

    private int indexOf(String prefix) {
        for (int i = 0; i < kit.requests.size(); i++) {
            if (kit.requests.get(i).startsWith(prefix)) {
                return i;
            }
        }
        return -1;
    }

    private static MessageResponse encrypted(long number, String sessionId) {
        return new MessageResponse(number, number, CHAT, UUID.randomUUID().toString(), RAHUL.id(), RAHUL.username(),
                MessageType.ENCRYPTED, null, null, null, NOW, "Y2lwaGVydGV4dA==", sessionId, 0L, "c2ln");
    }

    private static MemberDetails member(UserSummary user) {
        return new MemberDetails(user.id(), user.name(), user.username(), MemberRole.MEMBER);
    }
}
