package com.cipherly.common.conversation;

import jakarta.validation.constraints.NotNull;

public record GroupSettingsRequest(@NotNull Boolean onlyAdminsCanPost) {
}
