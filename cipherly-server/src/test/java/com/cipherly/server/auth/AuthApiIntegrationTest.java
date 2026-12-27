package com.cipherly.server.auth;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.cipherly.server.support.ApiTestClient;
import com.cipherly.server.support.ApiTestClient.TestUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mockMvc);
    }

    @Test
    void registeredUserCanLogInAndCallProtectedEndpoints() throws Exception {
        TestUser likith = api.registerAndLogin("likith");

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, likith.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(likith.username()))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void protectedEndpointRejectsMissingToken() throws Exception {
        mockMvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointRejectsTamperedToken() throws Exception {
        TestUser likith = api.registerAndLogin("likith");

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, likith.bearer() + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerRejectsDuplicateUsername() throws Exception {
        TestUser likith = api.registerAndLogin("likith");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApiTestClient.registerJson("Other", likith.username(), "other@test.com")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Username is already taken: " + likith.username()));
    }

    @Test
    void registerRejectsAnEmailThatIsAlreadyRegisteredEvenInOtherCapitals() throws Exception {
        TestUser likith = api.registerAndLogin("likith");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApiTestClient.registerJson("Other", ApiTestClient.uniqueUsername("other"),
                                likith.email().toUpperCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("An account with this email already exists"));
    }

    @Test
    void registerRejectsInvalidInputWithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "username": "a b", "email": "not-an-email", "password": "short"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists())
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        TestUser likith = api.registerAndLogin("likith");

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s", "password": "WrongPassword"}""".formatted(likith.email())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void searchFindsOtherUsersButNotYourself() throws Exception {
        TestUser rahul = api.registerAndLogin("rahul");
        TestUser searcher = api.registerAndLogin("searcher");

        mockMvc.perform(get("/api/users/search").param("q", rahul.username())
                        .header(HttpHeaders.AUTHORIZATION, searcher.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].username").value(rahul.username()));
    }
}
