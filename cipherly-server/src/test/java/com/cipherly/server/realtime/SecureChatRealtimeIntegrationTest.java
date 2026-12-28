package com.cipherly.server.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.common.realtime.Destinations;
import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import com.cipherly.server.support.StompTestClient;
import com.cipherly.server.support.StompTestClient.Frame;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Key shares and membership changes reach online clients straight away. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecureChatRealtimeIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Value("${local.server.port}")
    private int port;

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
    void aKeyShareIsPushedToTheRecipientLive() throws Exception {
        UUID group = api.createGroup(likith, "Team", rahul);
        try (StompTestClient rahulsDevice = connected(rahul)) {
            String keyShares = rahulsDevice.subscribe(Destinations.TO_DEVICE);

            mockMvc.perform(post("/api/to-device")
                            .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"conversationId": "%s", "messages": [{"recipientId": "%s", "ciphertext": "c2hhcmU="}]}"""
                                    .formatted(group, rahul.id())))
                    .andExpect(status().isAccepted());

            Frame frame = rahulsDevice.awaitMessage(keyShares);
            assertThat(JsonPath.<String>read(frame.body(), "$.ciphertext")).isEqualTo("c2hhcmU=");
            assertThat(JsonPath.<String>read(frame.body(), "$.senderId")).isEqualTo(likith.id().toString());
        }
    }

    @Test
    void whenSomeoneIsRemovedBothTheRemainingMembersAndThePersonRemovedAreTold() throws Exception {
        TestUser asha = api.registerAndLogin("Asha");
        UUID group = api.createGroup(likith, "Team", rahul, asha);
        try (StompTestClient rahulsDevice = connected(rahul); StompTestClient ashasDevice = connected(asha)) {
            String rahulsEvents = rahulsDevice.subscribe(Destinations.MEMBERSHIP);
            String ashasEvents = ashasDevice.subscribe(Destinations.MEMBERSHIP);

            mockMvc.perform(delete("/api/groups/{g}/members/{m}", group, asha.id())
                            .header(HttpHeaders.AUTHORIZATION, likith.bearer()))
                    .andExpect(status().isNoContent());

            for (Frame frame : List.of(rahulsDevice.awaitMessage(rahulsEvents), ashasDevice.awaitMessage(ashasEvents))) {
                assertThat(JsonPath.<String>read(frame.body(), "$.change")).isEqualTo("LEFT");
                assertThat(JsonPath.<String>read(frame.body(), "$.conversationId")).isEqualTo(group.toString());
                assertThat(JsonPath.<List<String>>read(frame.body(), "$.userIds")).containsExactly(asha.id().toString());
            }
        }
    }

    @Test
    void membersAreToldWhenSomeoneJoins() throws Exception {
        TestUser asha = api.registerAndLogin("Asha");
        UUID group = api.createGroup(likith, "Team", rahul);
        try (StompTestClient rahulsDevice = connected(rahul)) {
            String events = rahulsDevice.subscribe(Destinations.MEMBERSHIP);

            mockMvc.perform(post("/api/groups/{g}/members", group)
                            .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userIds\": " + ApiTestClient.idsJson(asha) + "}"))
                    .andExpect(status().isOk());

            Frame frame = rahulsDevice.awaitMessage(events);
            assertThat(JsonPath.<String>read(frame.body(), "$.change")).isEqualTo("JOINED");
            assertThat(JsonPath.<List<String>>read(frame.body(), "$.userIds")).containsExactly(asha.id().toString());
        }
    }

    private StompTestClient connected(TestUser user) throws InterruptedException {
        StompTestClient client = StompTestClient.open(port, user.token());
        assertThat(client.connect().command()).isEqualTo("CONNECTED");
        return client;
    }
}
