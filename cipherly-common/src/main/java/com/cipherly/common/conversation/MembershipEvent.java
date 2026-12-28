package com.cipherly.common.conversation;

import java.util.List;
import java.util.UUID;

/**
 * Pushed when people join or leave a group. In a secure group it tells each sender to share its
 * session with new members, or to start a new session that removed members never get.
 */
public record MembershipEvent(UUID conversationId, List<UUID> userIds, MembershipChange change) {
}
