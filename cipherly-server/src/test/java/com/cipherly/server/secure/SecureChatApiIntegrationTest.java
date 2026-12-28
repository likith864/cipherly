package com.cipherly.server.secure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import com.jayway.jsonpath.JsonPath;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.UUID;
import org.hamcrest.Matchers;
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

/** The server's side of secure chats: the key directory, key shares, and storing ciphertext it can't read. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecureChatApiIntegrationTest {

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
    void publishedPublicKeysCanBeFetchedByOthers() throws Exception {
        String identityKey = publicKey("X25519");
        String signingKey = publicKey("Ed25519");

        publishKeys(likith, identityKey, signingKey).andExpect(status().isOk());

        mockMvc.perform(get("/api/keys/{id}", likith.id()).header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.identityKey").value(identityKey))
                .andExpect(jsonPath("$.signingKey").value(signingKey));
    }

    @Test
    void publishingAgainReplacesTheKeys() throws Exception {
        publishKeys(likith, publicKey("X25519"), publicKey("Ed25519"));
        String newIdentityKey = publicKey("X25519");

        publishKeys(likith, newIdentityKey, publicKey("Ed25519")).andExpect(status().isOk());

        mockMvc.perform(get("/api/keys/{id}", likith.id()).header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(jsonPath("$.identityKey").value(newIdentityKey));
    }

    @Test
    void somethingThatIsNotAPublicKeyOfTheRightKindIsRejected() throws Exception {
        publishKeys(likith, publicKey("Ed25519"), publicKey("Ed25519")) // swapped: identity must be X25519
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("identityKey must be a Base64 X25519 public key"));
        publishKeys(likith, publicKey("X25519"), "not-base64!")
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void fetchingKeysOfSomeoneWhoHasNotPublishedAnyIsNotFound() throws Exception {
        mockMvc.perform(get("/api/keys/{id}", rahul.id()).header(HttpHeaders.AUTHORIZATION, likith.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void aSecureDirectChatIsSeparateFromThePlainOneWithTheSamePerson() throws Exception {
        UUID plain = api.startDirectChat(likith, rahul);
        UUID secure = startSecureChat(likith, rahul);

        assertThat(secure).isNotEqualTo(plain);
        assertThat(startSecureChat(rahul, likith)).isEqualTo(secure); // either side gets the same secure chat
    }

    @Test
    void aSecureChatStoresCiphertextAndHandsItBackUnchanged() throws Exception {
        UUID chat = startSecureChat(likith, rahul);

        send(likith, chat, encryptedJson("c2VjcmV0LWJ5dGVz", "session-1", 0)).andExpect(status().isCreated());

        mockMvc.perform(get("/api/conversations/{c}/messages", chat).header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("ENCRYPTED"))
                .andExpect(jsonPath("$[0].ciphertext").value("c2VjcmV0LWJ5dGVz"))
                .andExpect(jsonPath("$[0].content").value(Matchers.nullValue()))
                .andExpect(jsonPath("$[0].sessionId").value("session-1"))
                .andExpect(jsonPath("$[0].messageIndex").value(0))
                .andExpect(jsonPath("$[0].signature").value("c2lnbmF0dXJl"));
    }

    @Test
    void aSecureChatRefusesPlainText() throws Exception {
        UUID chat = startSecureChat(likith, rahul);

        send(likith, chat, """
                {"clientMessageId": "%s", "type": "TEXT", "content": "readable by the server"}"""
                .formatted(UUID.randomUUID()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Messages in a secure chat must be ENCRYPTED"));
    }

    @Test
    void anEncryptedMessageMustSayHowToDecryptIt() throws Exception {
        UUID chat = startSecureChat(likith, rahul);

        send(likith, chat, """
                {"clientMessageId": "%s", "type": "ENCRYPTED", "ciphertext": "YWJj"}""".formatted(UUID.randomUUID()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void aPlainChatRefusesEncryptedMessages() throws Exception {
        UUID chat = api.startDirectChat(likith, rahul);

        send(likith, chat, encryptedJson("YWJj", "session-1", 0)).andExpect(status().isUnprocessableContent());
    }

    @Test
    void aSecureGroupCanBeCreated() throws Exception {
        mockMvc.perform(post("/api/groups")
                        .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Team", "type": "SECURE_GROUP", "memberIds": ["%s"]}""".formatted(rahul.id())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("SECURE_GROUP"));
    }

    @Test
    void keySharesWaitForTheRecipientUntilAcknowledged() throws Exception {
        UUID chat = startSecureChat(likith, rahul);

        shareKey(likith, chat, rahul, "c2VhbGVkLXNoYXJl").andExpect(status().isAccepted());

        String pending = mockMvc.perform(get("/api/to-device").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ciphertext").value("c2VhbGVkLXNoYXJl"))
                .andExpect(jsonPath("$[0].senderId").value(likith.id().toString()))
                .andExpect(jsonPath("$[0].conversationId").value(chat.toString()))
                .andReturn().getResponse().getContentAsString();
        long shareId = JsonPath.<Integer>read(pending, "$[0].id").longValue();

        mockMvc.perform(post("/api/to-device/ack")
                        .header(HttpHeaders.AUTHORIZATION, rahul.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\": [" + shareId + "]}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/to-device").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void someoneElseCannotAcknowledgeYourKeyShares() throws Exception {
        UUID chat = startSecureChat(likith, rahul);
        shareKey(likith, chat, rahul, "c2hhcmU=");
        String pending = mockMvc.perform(get("/api/to-device").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andReturn().getResponse().getContentAsString();
        long shareId = JsonPath.<Integer>read(pending, "$[0].id").longValue();

        mockMvc.perform(post("/api/to-device/ack")
                .header(HttpHeaders.AUTHORIZATION, likith.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\": [" + shareId + "]}"));

        mockMvc.perform(get("/api/to-device").header(HttpHeaders.AUTHORIZATION, rahul.bearer()))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void keySharesOnlyGoToMembersOfTheChat() throws Exception {
        TestUser outsider = api.registerAndLogin("Outsider");
        UUID chat = startSecureChat(likith, rahul);

        shareKey(likith, chat, outsider, "c2hhcmU=").andExpect(status().isUnprocessableContent());
        shareKey(outsider, chat, rahul, "c2hhcmU=").andExpect(status().is4xxClientError());
    }

    private ResultActions publishKeys(TestUser user, String identityKey, String signingKey) throws Exception {
        return mockMvc.perform(put("/api/keys/me")
                .header(HttpHeaders.AUTHORIZATION, user.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"identityKey": "%s", "signingKey": "%s"}""".formatted(identityKey, signingKey)));
    }

    private UUID startSecureChat(TestUser requester, TestUser participant) throws Exception {
        String body = mockMvc.perform(post("/api/conversations")
                        .header(HttpHeaders.AUTHORIZATION, requester.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type": "SECURE_DIRECT", "participantId": "%s"}""".formatted(participant.id())))
                .andExpect(jsonPath("$.type").value("SECURE_DIRECT"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private ResultActions send(TestUser sender, UUID chat, String json) throws Exception {
        return mockMvc.perform(post("/api/conversations/{c}/messages", chat)
                .header(HttpHeaders.AUTHORIZATION, sender.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    private ResultActions shareKey(TestUser sender, UUID chat, TestUser recipient, String ciphertext)
            throws Exception {
        return mockMvc.perform(post("/api/to-device")
                .header(HttpHeaders.AUTHORIZATION, sender.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"conversationId": "%s", "messages": [{"recipientId": "%s", "ciphertext": "%s"}]}"""
                        .formatted(chat, recipient.id(), ciphertext)));
    }

    private static String encryptedJson(String ciphertext, String sessionId, long index) {
        return """
                {"clientMessageId": "%s", "type": "ENCRYPTED", "ciphertext": "%s", "sessionId": "%s",
                 "messageIndex": %d, "signature": "c2lnbmF0dXJl"}""".formatted(UUID.randomUUID(), ciphertext,
                sessionId, index);
    }

    private static String publicKey(String algorithm) throws Exception {
        return Base64.getEncoder().encodeToString(
                KeyPairGenerator.getInstance(algorithm).generateKeyPair().getPublic().getEncoded());
    }
}
