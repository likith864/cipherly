package com.cipherly.client.api;

import com.cipherly.common.conversation.AddMembersRequest;
import com.cipherly.common.conversation.ChangeRoleRequest;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.ConversationType;
import com.cipherly.common.conversation.CreateGroupRequest;
import com.cipherly.common.conversation.GroupSettingsRequest;
import com.cipherly.common.conversation.MemberRole;
import java.util.List;
import java.util.UUID;

public final class GroupApi {

    private final HttpJsonClient http;

    public GroupApi(HttpJsonClient http) {
        this.http = http;
    }

    /** New groups are end-to-end encrypted: secure by default. */
    public ConversationDetails create(String name, List<UUID> memberIds) {
        return http.post("/api/groups", new CreateGroupRequest(name, memberIds, ConversationType.SECURE_GROUP),
                ConversationDetails.class);
    }

    public ConversationDetails addMembers(UUID groupId, List<UUID> userIds) {
        return http.post(groupPath(groupId) + "/members", new AddMembersRequest(userIds), ConversationDetails.class);
    }

    public void removeMember(UUID groupId, UUID userId) {
        http.delete(groupPath(groupId) + "/members/" + userId);
    }

    public ConversationDetails changeRole(UUID groupId, UUID userId, MemberRole role) {
        return http.patch(groupPath(groupId) + "/members/" + userId, new ChangeRoleRequest(role),
                ConversationDetails.class);
    }

    public ConversationDetails setAdminsOnly(UUID groupId, boolean onlyAdminsCanPost) {
        return http.patch(groupPath(groupId) + "/settings", new GroupSettingsRequest(onlyAdminsCanPost),
                ConversationDetails.class);
    }

    public void leave(UUID groupId) {
        http.post(groupPath(groupId) + "/leave", null);
    }

    private static String groupPath(UUID groupId) {
        return "/api/groups/" + groupId;
    }
}
