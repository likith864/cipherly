package com.cipherly.server.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.common.realtime.Destinations;
import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import com.cipherly.server.support.StompTestClient;
import com.cipherly.server.support.StompTestClient.Frame;
import com.jayway.jsonpath.JsonPath;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

/** Starts the real server on a random port and talks STOMP to it over a real WebSocket. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RealtimeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Value("${local.server.port}")
    private int port;

    private ApiTestClient api;
    private TestUser likith;
    private TestUser rahul;
    private UUID chatId;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiTestClient(mockMvc);
        likith = api.registerAndLogin("Likith");
        rahul = api.registerAndLogin("Rahul");
        chatId = api.startDirectChat(likith, rahul);
    }

    @Test
    void recipientReceivesAMessageLive() throws Exception {
        try (StompTestClient rahulsDevice = connected(rahul)) {
            String messages = rahulsDevice.subscribe(Destinations.MESSAGES);

            sendOverRest(likith, "Are you online?");

            Frame frame = rahulsDevice.awaitMessage(messages);
            assertThat(JsonPath.<String>read(frame.body(), "$.content")).isEqualTo("Are you online?");
            assertThat(JsonPath.<String>read(frame.body(), "$.senderUsername")).isEqualTo(likith.username());
        }
    }

    @Test
    void senderIsToldLiveWhenTheMessageIsDelivered() throws Exception {
        long messageId = sendOverRest(likith, "Tell me when you get this");

        try (StompTestClient likithsDevice = connected(likith)) {
            String receipts = likithsDevice.subscribe(Destinations.RECEIPTS);

            acknowledge(rahul, messageId, "DELIVERED");

            Frame frame = likithsDevice.awaitMessage(receipts);
            assertThat(JsonPath.<Integer>read(frame.body(), "$.messageId").longValue()).isEqualTo(messageId);
            assertThat(JsonPath.<String>read(frame.body(), "$.status")).isEqualTo("DELIVERED");
        }
    }

    @Test
    void messagesCanBeSentOverTheWebSocket() throws Exception {
        try (StompTestClient likithsDevice = connected(likith); StompTestClient rahulsDevice = connected(rahul)) {
            String likithsMessages = likithsDevice.subscribe(Destinations.MESSAGES);
            String rahulsMessages = rahulsDevice.subscribe(Destinations.MESSAGES);

            likithsDevice.send(Destinations.send(chatId), """
                    {"clientMessageId": "ws-1", "type": "TEXT", "content": "Sent over STOMP"}""");

            assertThat(JsonPath.<String>read(rahulsDevice.awaitMessage(rahulsMessages).body(), "$.content"))
                    .isEqualTo("Sent over STOMP");
            assertThat(JsonPath.<String>read(likithsDevice.awaitMessage(likithsMessages).body(), "$.clientMessageId"))
                    .isEqualTo("ws-1");
        }
    }

    @Test
    void rejectedSendIsReportedOnTheErrorsQueue() throws Exception {
        TestUser outsider = api.registerAndLogin("Outsider");
        try (StompTestClient outsidersDevice = connected(outsider)) {
            String errors = outsidersDevice.subscribe(Destinations.ERRORS);

            outsidersDevice.send(Destinations.send(chatId), """
                    {"clientMessageId": "ws-x", "type": "TEXT", "content": "Let me in"}""");

            Frame frame = outsidersDevice.awaitMessage(errors);
            assertThat(JsonPath.<String>read(frame.body(), "$.detail"))
                    .isEqualTo("You are not a member of this conversation");
        }
    }

    @Test
    void connectingWithoutAValidTokenIsRefusedAtTheHandshake() {
        assertThatThrownBy(() -> StompTestClient.open(port, "not-a-real-token"))
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(WebSocketHandshakeException.class);
    }

    @Test
    void cannotSubscribeOrSendToRawBrokerDestinations() throws Exception {
        try (StompTestClient device = connected(likith)) {
            String rawQueue = device.subscribe("/queue/eavesdrop");

            device.send("/queue/eavesdrop", """
                    {"content": "this should never reach the broker"}""");

            device.assertNoMessage(rawQueue, Duration.ofSeconds(1));
        }
    }

    @Test
    void messagesSentQuicklyAreSavedInTheOrderSent() throws Exception {
        int count = 20;
        try (StompTestClient likithsDevice = connected(likith)) {
            String echoes = likithsDevice.subscribe(Destinations.MESSAGES);

            for (int i = 0; i < count; i++) {
                likithsDevice.send(Destinations.send(chatId), """
                        {"clientMessageId": "order-%d", "type": "TEXT", "content": "message %d"}"""
                        .formatted(i, i));
            }
            for (int i = 0; i < count; i++) {
                likithsDevice.awaitMessage(echoes);
            }
        }

        String history = mockMvc.perform(get("/api/conversations/{c}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andReturn().getResponse().getContentAsString();
        List<String> newestFirst = JsonPath.read(history, "$[*].content");
        List<String> expected = IntStream.range(0, count).mapToObj(i -> "message " + i).toList();
        assertThat(newestFirst.reversed()).isEqualTo(expected);
    }

    @Test
    void messagesSentWhileOfflineAreWaitingAfterReconnect() throws Exception {
        long messageId = sendOverRest(likith, "You were offline");

        mockMvc.perform(get("/api/messages/undelivered").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(messageId));

        acknowledge(rahul, messageId, "DELIVERED");

        mockMvc.perform(get("/api/messages/undelivered").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void theServerClosesTheConnectionWhenItsTokenExpires() throws Exception {
        String twoSecondToken = tokenFor(likith, Duration.ofSeconds(2));

        try (StompTestClient device = StompTestClient.open(port, twoSecondToken)) {
            assertThat(device.connect().command()).isEqualTo("CONNECTED");

            assertThat(device.awaitClose(Duration.ofSeconds(10))).isEqualTo(TokenExpiryCloser.TOKEN_EXPIRED.getCode());
        }
    }

    /** A token like the server's own, but with a lifetime the test chooses. */
    private String tokenFor(TestUser user, Duration lifetime) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("cipherly")
                .subject(user.id().toString())
                .issuedAt(now)
                .expiresAt(now.plus(lifetime))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private StompTestClient connected(TestUser user) throws InterruptedException {
        StompTestClient client = StompTestClient.open(port, user.token());
        assertThat(client.connect().command()).isEqualTo("CONNECTED");
        return client;
    }

    private long sendOverRest(TestUser sender, String content) throws Exception {
        String body = mockMvc.perform(post("/api/conversations/{c}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, sender.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientMessageId": "%s", "type": "TEXT", "content": "%s"}"""
                                .formatted(UUID.randomUUID(), content)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<Integer>read(body, "$.id").longValue();
    }

    private void acknowledge(TestUser recipient, long messageId, String status) throws Exception {
        mockMvc.perform(post("/api/messages/ack")
                        .header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"messageIds": [%d], "status": "%s"}""".formatted(messageId, status)))
                .andExpect(status().isNoContent());
    }
}
