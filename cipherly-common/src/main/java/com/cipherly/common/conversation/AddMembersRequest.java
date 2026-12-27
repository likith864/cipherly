package com.cipherly.common.conversation;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record AddMembersRequest(@NotEmpty List<@NotNull UUID> userIds) {
}
