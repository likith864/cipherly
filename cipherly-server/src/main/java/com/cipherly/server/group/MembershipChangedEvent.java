package com.cipherly.server.group;

import com.cipherly.common.conversation.MembershipEvent;
import java.util.List;
import java.util.UUID;

/**
 * @param notifyUserIds everyone who should hear about it: the members after the change, plus
 *                      anyone who just left, so their client knows too
 */
public record MembershipChangedEvent(MembershipEvent event, List<UUID> notifyUserIds) {
}
