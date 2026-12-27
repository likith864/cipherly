package com.cipherly.common.conversation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationDetails(
        UUID id,
        ConversationType type,
        String title,
        boolean onlyAdminsCanPost,
        List<MemberDetails> members,
        Instant createdAt) {
}
