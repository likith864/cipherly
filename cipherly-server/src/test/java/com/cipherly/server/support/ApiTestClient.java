package com.cipherly.server.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test helper that hides the HTTP details of common steps, so tests read as steps of the
 * scenario (Chapter 9: a domain-specific testing language).
 */
public final class ApiTestClient {

    public static final String PASSWORD = "Password123";

    private final MockMvc mockMvc;

    public ApiTestClient(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    /** Registers a user with a unique username, logs in, and returns the user with a token. */
    public TestUser registerAndLogin(String name) throws Exception {
        String username = uniqueUsername(name);
        String email = username + "@test.com";
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(name, username, email)))
                .andExpect(status().isCreated());
        String token = login(email, PASSWORD);
        String me = mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new TestUser(UUID.fromString(JsonPath.read(me, "$.id")), name, username, email, token);
    }

    public String login(String email, String password) throws Exception {
        String body = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    public UUID startDirectChat(TestUser requester, TestUser participant) throws Exception {
        String body = mockMvc.perform(post("/api/conversations")
                        .header(HttpHeaders.AUTHORIZATION, requester.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type": "DIRECT", "participantId": "%s"}""".formatted(participant.id())))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    public UUID createGroup(TestUser creator, String name, TestUser... members) throws Exception {
        String body = mockMvc.perform(post("/api/groups")
                        .header(HttpHeaders.AUTHORIZATION, creator.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(groupJson(name, members)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    public static String groupJson(String name, TestUser... members) {
        return """
                {"name": "%s", "memberIds": %s}""".formatted(name, idsJson(members));
    }

    public static String idsJson(TestUser... users) {
        return List.of(users).stream()
                .map(user -> "\"" + user.id() + "\"")
                .collect(Collectors.joining(", ", "[", "]"));
    }

    public static String registerJson(String name, String username, String email) {
        return """
                {"name": "%s", "username": "%s", "email": "%s", "password": "%s"}"""
                .formatted(name, username, email, PASSWORD);
    }

    public static String uniqueUsername(String prefix) {
        return (prefix + "_" + UUID.randomUUID().toString().substring(0, 8)).toLowerCase();
    }

    public record TestUser(UUID id, String name, String username, String email, String token) {

        public String bearer() {
            return "Bearer " + token;
        }
    }
}
