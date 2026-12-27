package com.cipherly.server.group;

import com.cipherly.common.conversation.AddMembersRequest;
import com.cipherly.common.conversation.ChangeRoleRequest;
import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.CreateGroupRequest;
import com.cipherly.common.conversation.GroupSettingsRequest;
import com.cipherly.server.security.CurrentUserId;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/groups")
public class GroupController {

    private final GroupService groupService;

    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationDetails createGroup(@Valid @RequestBody CreateGroupRequest request,
                                           @CurrentUserId UUID userId) {
        return groupService.createGroup(request, userId);
    }

    @PostMapping("/{groupId}/members")
    public ConversationDetails addMembers(@PathVariable UUID groupId, @Valid @RequestBody AddMembersRequest request,
                                          @CurrentUserId UUID userId) {
        return groupService.addMembers(groupId, request.userIds(), userId);
    }

    @DeleteMapping("/{groupId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable UUID groupId, @PathVariable UUID memberId, @CurrentUserId UUID userId) {
        groupService.removeMember(groupId, memberId, userId);
    }

    @PatchMapping("/{groupId}/members/{memberId}")
    public ConversationDetails changeRole(@PathVariable UUID groupId, @PathVariable UUID memberId,
                                          @Valid @RequestBody ChangeRoleRequest request, @CurrentUserId UUID userId) {
        return groupService.changeRole(groupId, memberId, request.role(), userId);
    }

    @PatchMapping("/{groupId}/settings")
    public ConversationDetails changeSettings(@PathVariable UUID groupId,
                                              @Valid @RequestBody GroupSettingsRequest request,
                                              @CurrentUserId UUID userId) {
        return groupService.changePostingMode(groupId, request.onlyAdminsCanPost(), userId);
    }

    @PostMapping("/{groupId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@PathVariable UUID groupId, @CurrentUserId UUID userId) {
        groupService.leave(groupId, userId);
    }
}
