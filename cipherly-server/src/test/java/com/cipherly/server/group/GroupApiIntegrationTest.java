package com.cipherly.server.group;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

/** The group size limit is lowered to 3 so the limit can be tested without hundreds of users. */
@SpringBootTest(properties = "cipherly.groups.max-members=3")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GroupApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private ApiTestClient api;
    private TestUser admin;
    private TestUser rahul;
    private TestUser priya;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiTestClient(mockMvc);
        admin = api.registerAndLogin("Admin");
        rahul = api.registerAndLogin("Rahul");
        priya = api.registerAndLogin("Priya");
    }

    @Test
    void creatorBecomesAdminAndOthersBecomeMembers() throws Exception {
        mockMvc.perform(post("/api/groups")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ApiTestClient.groupJson("L&C Batch", rahul)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("GROUP"))
                .andExpect(jsonPath("$.title").value("L&C Batch"))
                .andExpect(jsonPath("$.members", hasSize(2)))
                .andExpect(jsonPath("$.members[?(@.userId == '%s')].role", admin.id()).value("ADMIN"))
                .andExpect(jsonPath("$.members[?(@.userId == '%s')].role", rahul.id()).value("MEMBER"));
    }

    @Test
    void adminCanAddAndRemoveMembers() throws Exception {
        UUID groupId = api.createGroup(admin, "Team", rahul);

        addMembers(admin, groupId, priya)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members", hasSize(3)));

        mockMvc.perform(delete("/api/groups/{g}/members/{u}", groupId, priya.id())
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/conversations/{id}", groupId).header(HttpHeaders.AUTHORIZATION, priya.bearer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotAddMembers() throws Exception {
        UUID groupId = api.createGroup(admin, "Team", rahul);

        addMembers(rahul, groupId, priya)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only group admins can do this"));
    }

    @Test
    void groupCannotGrowPastTheMemberLimit() throws Exception {
        UUID groupId = api.createGroup(admin, "Team", rahul, priya);
        TestUser fourth = api.registerAndLogin("Fourth");

        addMembers(admin, groupId, fourth).andExpect(status().isUnprocessableContent());
    }

    @Test
    void lastAdminCannotLeaveUntilAnotherMemberIsPromoted() throws Exception {
        UUID groupId = api.createGroup(admin, "Team", rahul);

        leave(admin, groupId).andExpect(status().isUnprocessableContent());

        changeRole(admin, groupId, rahul, "ADMIN").andExpect(status().isOk());
        leave(admin, groupId).andExpect(status().isNoContent());
    }

    @Test
    void lastAdminCannotBeDemoted() throws Exception {
        UUID groupId = api.createGroup(admin, "Team", rahul);

        changeRole(admin, groupId, admin, "MEMBER").andExpect(status().isUnprocessableContent());
    }

    @Test
    void adminCanTurnOnAdminsOnlyPosting() throws Exception {
        UUID groupId = api.createGroup(admin, "Announcements", rahul);

        mockMvc.perform(patch("/api/groups/{g}/settings", groupId)
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"onlyAdminsCanPost": true}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlyAdminsCanPost").value(true));
    }

    private ResultActions addMembers(TestUser requester, UUID groupId, TestUser... users) throws Exception {
        return mockMvc.perform(post("/api/groups/{g}/members", groupId)
                .header(HttpHeaders.AUTHORIZATION, requester.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"userIds": %s}""".formatted(ApiTestClient.idsJson(users))));
    }

    private ResultActions changeRole(TestUser requester, UUID groupId, TestUser member, String role)
            throws Exception {
        return mockMvc.perform(patch("/api/groups/{g}/members/{u}", groupId, member.id())
                .header(HttpHeaders.AUTHORIZATION, requester.bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"role": "%s"}""".formatted(role)));
    }

    private ResultActions leave(TestUser user, UUID groupId) throws Exception {
        return mockMvc.perform(post("/api/groups/{g}/leave", groupId)
                .header(HttpHeaders.AUTHORIZATION, user.bearer()));
    }
}
