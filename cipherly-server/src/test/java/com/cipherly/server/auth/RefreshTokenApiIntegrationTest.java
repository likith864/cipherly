package com.cipherly.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import com.jayway.jsonpath.JsonPath;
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

/** Refresh tokens against the real API and database: rotation, reuse detection and logout. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RefreshTokenApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private TestUser likith;
    private String firstRefreshToken;

    @BeforeEach
    void setUp() throws Exception {
        likith = new ApiTestClient(mockMvc).registerAndLogin("likith");
        firstRefreshToken = JsonPath.read(login(likith), "$.refreshToken");
    }

    @Test
    void refreshingGivesANewAccessTokenThatWorksAndANewRefreshToken() throws Exception {
        String body = refresh(firstRefreshToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresInSeconds").value(3600))
                .andReturn().getResponse().getContentAsString();
        String newAccessToken = JsonPath.read(body, "$.accessToken");
        String newRefreshToken = JsonPath.read(body, "$.refreshToken");

        assertThat(newRefreshToken).isNotEqualTo(firstRefreshToken);
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(likith.username()));
    }

    @Test
    void aRefreshTokenWorksOnlyOnce() throws Exception {
        refresh(firstRefreshToken).andExpect(status().isOk());

        refresh(firstRefreshToken)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Your session has expired. Log in again"));
    }

    /** A used token coming back means someone copied it, so the newer token is revoked too. */
    @Test
    void reusingAnOldRefreshTokenRevokesTheNewerOneToo() throws Exception {
        String secondRefreshToken = JsonPath.read(
                refresh(firstRefreshToken).andReturn().getResponse().getContentAsString(), "$.refreshToken");

        refresh(firstRefreshToken).andExpect(status().isUnauthorized());

        refresh(secondRefreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesTheRefreshToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout").contentType(MediaType.APPLICATION_JSON).content(tokenJson(firstRefreshToken)))
                .andExpect(status().isNoContent());

        refresh(firstRefreshToken).andExpect(status().isUnauthorized());
    }

    @Test
    void anUnknownRefreshTokenIsRefused() throws Exception {
        refresh("made-up-token").andExpect(status().isUnauthorized());
    }

    @Test
    void aBlankRefreshTokenIsAValidationError() throws Exception {
        refresh("").andExpect(status().isBadRequest());
    }

    private String login(TestUser user) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "%s"}""".formatted(user.email(), ApiTestClient.PASSWORD)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions refresh(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(tokenJson(refreshToken)));
    }

    private static String tokenJson(String refreshToken) {
        return """
                {"refreshToken": "%s"}""".formatted(refreshToken);
    }
}
