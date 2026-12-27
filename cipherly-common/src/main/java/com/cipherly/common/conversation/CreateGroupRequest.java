package com.cipherly.common.conversation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** The creator is added automatically as the first admin, so memberIds can be empty. */
public record CreateGroupRequest(@NotBlank @Size(max = 100) String name, @NotNull List<@NotNull UUID> memberIds) {
}
