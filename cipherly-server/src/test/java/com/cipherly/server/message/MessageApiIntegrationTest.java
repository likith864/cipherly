package com.cipherly.server.message;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MessageApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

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
    void recipientSeesTheMessageInHistory() throws Exception {
        send(likith, chatId, "client-1", "Hey Rahul, did you push the code?")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderUsername").value(likith.username()));

        history(rahul, chatId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].content").value("Hey Rahul, did you push the code?"));
    }

    @Test
    void resendingTheSameClientMessageIdDoesNotCreateADuplicate() throws Exception {
        long firstId = idOf(send(likith, chatId, "client-retry", "Hello").andExpect(status().isCreated()));

        send(likith, chatId, "client-retry", "Hello")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(firstId));
        history(likith, chatId).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void nonMemberCannotSendOrReadHistory() throws Exception {
        TestUser outsider = api.registerAndLogin("Outsider");

        send(outsider, chatId, "client-x", "Let me in").andExpect(status().isForbidden());
        history(outsider, chatId).andExpect(status().isForbidden());
    }

    @Test
    void onlyAdminsCanPostInAnAdminsOnlyGroup() throws Exception {
        UUID groupId = api.createGroup(likith, "Announcements", rahul);
        mockMvc.perform(patch("/api/groups/{g}/settings", groupId)
                        .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"onlyAdminsCanPost": true}"""))
                .andExpect(status().isOk());

        send(rahul, groupId, "client-member", "Can I post?")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only admins can post in this group"));
        send(likith, groupId, "client-admin", "Release is on Friday").andExpect(status().isCreated());
    }

    @Test
    void replyMustPointAtAMessageInTheSameConversation() throws Exception {
        UUID otherChat = api.startDirectChat(likith, api.registerAndLogin("Priya"));
        long elsewhere = idOf(send(likith, otherChat, "client-elsewhere", "Different chat"));

        sendReply(likith, chatId, "client-bad-reply", "Replying", elsewhere)
                .andExpect(status().isUnprocessableContent());

        long original = idOf(send(likith, chatId, "client-original", "Original"));
        sendReply(rahul, chatId, "client-good-reply", "Got it", original)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.replyToMessageId").value(original));
    }

    @Test
    void clientsCannotSendSystemMessages() throws Exception {
        mockMvc.perform(post("/api/conversations/{c}/messages", chatId)
                        .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"clientMessageId": "client-sys", "type": "SYSTEM", "content": "Fake notice"}"""))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void receiptMovesFromSentToDeliveredToRead() throws Exception {
        long messageId = idOf(send(likith, chatId, "client-receipt", "Did you get this?"));
        receipts(likith, messageId).andExpect(jsonPath("$[0].status").value("SENT"));

        acknowledge(rahul, messageId, "DELIVERED");
        receipts(likith, messageId).andExpect(jsonPath("$[0].status").value("DELIVERED"));

        history(rahul, chatId);
        receipts(likith, messageId)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].username").value(rahul.username()))
                .andExpect(jsonPath("$[0].status").value("READ"));

        acknowledge(rahul, messageId, "DELIVERED");
        receipts(likith, messageId).andExpect(jsonPath("$[0].status").value("READ"));
    }

    @Test
    void onlyTheSenderCanSeeTheReadByList() throws Exception {
        long messageId = idOf(send(likith, chatId, "client-private", "Hi"));

        receipts(rahul, messageId).andExpect(status().isForbidden());
    }

    @Test
    void inAGroupTheReadByListShowsReadersFirstThenDeliveredThenTheRest() throws Exception {
        TestUser asha = api.registerAndLogin("Asha");
        TestUser ravi = api.registerAndLogin("Ravi");
        TestUser kiran = api.registerAndLogin("Kiran");
        UUID groupId = api.createGroup(likith, "Team", kiran, asha, ravi, rahul);
        long messageId = idOf(send(likith, groupId, "client-group", "Standup in 5").andExpect(status().isCreated()));

        acknowledge(asha, messageId, "DELIVERED");
        acknowledge(ravi, messageId, "READ");
        acknowledge(rahul, messageId, "READ");

        receipts(likith, messageId)
                .andExpect(jsonPath("$[*].status").value(org.hamcrest.Matchers.contains(
                        "READ", "READ", "DELIVERED", "SENT")))
                .andExpect(jsonPath("$[2].username").value(asha.username()))
                .andExpect(jsonPath("$[3].username").value(kiran.username()));
    }

    @Test
    void historyPagesBackwardsWithBefore() throws Exception {
        long first = idOf(send(likith, chatId, "client-p1", "one"));
        long second = idOf(send(likith, chatId, "client-p2", "two"));
        idOf(send(likith, chatId, "client-p3", "three"));

        mockMvc.perform(get("/api/conversations/{c}/messages", chatId)
                        .param("before", String.valueOf(second + 1)).param("size", "2")
                        .header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[1].id").value(first));
    }

    @Test
    void messagesAreNumberedFromOneInEachChat() throws Exception {
        UUID otherChat = api.startDirectChat(likith, api.registerAndLogin("Priya"));

        send(likith, chatId, "client-n1", "first here").andExpect(jsonPath("$.number").value(1));
        send(rahul, chatId, "client-n2", "second here").andExpect(jsonPath("$.number").value(2));
        send(likith, otherChat, "client-n3", "first there").andExpect(jsonPath("$.number").value(1));
    }

    @Test
    void aReplyCarriesTheNumberOfTheMessageItAnswers() throws Exception {
        send(likith, chatId, "client-r1", "one");
        long second = idOf(send(likith, chatId, "client-r2", "two"));

        sendReply(rahul, chatId, "client-r3", "about two", second)
                .andExpect(jsonPath("$.number").value(3))
                .andExpect(jsonPath("$.replyToNumber").value(2));
    }

    @Test
    void aMessageCanBeFoundByItsNumberInTheChat() throws Exception {
        send(likith, chatId, "client-f1", "one");
        long second = idOf(send(likith, chatId, "client-f2", "two"));

        byNumber(rahul, chatId, 2).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(second));
        byNumber(rahul, chatId, 99).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("There is no message [#99] in this chat"));
        byNumber(api.registerAndLogin("Outsider"), chatId, 1).andExpect(status().isForbidden());
    }

    /**
     * Ten sends at the same moment, from two people. The conversation row lock makes them take
     * numbers one at a time; without it, two could read the same count and collide.
     */
    @Test
    void simultaneousSendsGetDistinctNumbers() throws Exception {
        int senders = 10;
        ExecutorService pool = Executors.newFixedThreadPool(senders);
        CountDownLatch startTogether = new CountDownLatch(1);
        List<Future<MockHttpServletResponse>> results = new ArrayList<>();
        for (int i = 0; i < senders; i++) {
            TestUser sender = i % 2 == 0 ? likith : rahul;
            String clientId = "client-race-" + i;
            results.add(pool.submit(() -> {
                startTogether.await();
                return send(sender, chatId, clientId, "race").andReturn().getResponse();
            }));
        }
        startTogether.countDown();

        List<Integer> numbers = new ArrayList<>();
        for (Future<MockHttpServletResponse> result : results) {
            MockHttpServletResponse response = result.get(30, TimeUnit.SECONDS);
            assertThat(response.getStatus()).isEqualTo(201);
            numbers.add(JsonPath.read(response.getContentAsString(), "$.number"));
        }
        pool.shutdown();

        assertThat(numbers).containsExactlyInAnyOrderElementsOf(IntStream.rangeClosed(1, senders).boxed().toList());
    }

    private ResultActions byNumber(TestUser viewer, UUID conversationId, long number) throws Exception {
        return mockMvc.perform(get("/api/conversations/{c}/messages/{n}", conversationId, number)
                .header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private ResultActions send(TestUser sender, UUID conversationId, String clientMessageId, String content)
            throws Exception {
        return mockMvc.perform(post("/api/conversations/{c}/messages", conversationId)
                .header(HttpHeaders.AUTHORIZATION, sender.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"clientMessageId": "%s", "type": "TEXT", "content": "%s"}"""
                        .formatted(clientMessageId, content)));
    }

    private ResultActions sendReply(TestUser sender, UUID conversationId, String clientMessageId, String content,
                                    long replyToId) throws Exception {
        return mockMvc.perform(post("/api/conversations/{c}/messages", conversationId)
                .header(HttpHeaders.AUTHORIZATION, sender.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"clientMessageId": "%s", "type": "TEXT", "content": "%s", "replyToMessageId": %d}"""
                        .formatted(clientMessageId, content, replyToId)));
    }

    private ResultActions history(TestUser viewer, UUID conversationId) throws Exception {
        return mockMvc.perform(get("/api/conversations/{c}/messages", conversationId)
                .header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private ResultActions receipts(TestUser viewer, long messageId) throws Exception {
        return mockMvc.perform(get("/api/messages/{m}/receipts", messageId)
                .header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private void acknowledge(TestUser recipient, long messageId, String status) throws Exception {
        mockMvc.perform(post("/api/messages/ack")
                        .header(HttpHeaders.AUTHORIZATION, recipient.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"messageIds": [%d], "status": "%s"}""".formatted(messageId, status)))
                .andExpect(status().isNoContent());
    }

    private static long idOf(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
