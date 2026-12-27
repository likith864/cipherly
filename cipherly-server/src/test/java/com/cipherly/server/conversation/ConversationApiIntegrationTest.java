package com.cipherly.server.conversation;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ConversationApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private ApiTestClient api;
    private TestUser likith;
    private TestUser rahul;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiTestClient(mockMvc);
        likith = api.registerAndLogin("Likith");
        rahul = api.registerAndLogin("Rahul");
    }

    @Test
    void startingADirectChatTwiceReturnsTheSameConversation() throws Exception {
        String firstId = startDirectChat(likith, rahul.id())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("DIRECT"))
                .andExpect(jsonPath("$.title").value("Rahul"))
                .andExpect(jsonPath("$.members", hasSize(2)))
                .andReturn().getResponse().getContentAsString();

        startDirectChat(rahul, likith.id())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(com.jayway.jsonpath.JsonPath.<String>read(firstId, "$.id")))
                .andExpect(jsonPath("$.title").value("Likith"));
    }

    @Test
    void chatAppearsInBothParticipantsChatLists() throws Exception {
        UUID conversationId = api.startDirectChat(likith, rahul);

        for (TestUser user : new TestUser[] {likith, rahul}) {
            mockMvc.perform(get("/api/conversations").header(HttpHeaders.AUTHORIZATION, user.bearer()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].id").value(conversationId.toString()));
        }
    }

    @Test
    void nonMemberCannotViewConversation() throws Exception {
        UUID conversationId = api.startDirectChat(likith, rahul);
        TestUser outsider = api.registerAndLogin("Outsider");

        mockMvc.perform(get("/api/conversations/{id}", conversationId)
                        .header(HttpHeaders.AUTHORIZATION, outsider.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void cannotStartChatWithYourself() throws Exception {
        startDirectChat(likith, likith.id()).andExpect(status().isUnprocessableContent());
    }

    @Test
    void cannotStartChatWithUnknownUser() throws Exception {
        startDirectChat(likith, UUID.randomUUID()).andExpect(status().isNotFound());
    }

    private ResultActions startDirectChat(TestUser requester, UUID participantId) throws Exception {
        return mockMvc.perform(post("/api/conversations")
                .header(HttpHeaders.AUTHORIZATION, requester.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"type": "DIRECT", "participantId": "%s"}""".formatted(participantId)));
    }
}
