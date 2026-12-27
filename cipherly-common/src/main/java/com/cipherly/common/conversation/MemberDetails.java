package com.cipherly.common.conversation;

import java.util.UUID;

public record MemberDetails(UUID userId, String name, String username, MemberRole role) {
}
