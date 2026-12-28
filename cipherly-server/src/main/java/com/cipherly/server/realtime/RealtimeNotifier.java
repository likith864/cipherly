package com.cipherly.server.realtime;

import com.cipherly.server.group.MembershipChangedEvent;
import com.cipherly.server.message.MessageSentEvent;
import com.cipherly.server.receipt.ReceiptsChangedEvent;
import com.cipherly.server.todevice.ToDeviceSentEvent;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Pushes saved changes to the people who need them. Runs only after the database transaction
 * commits, so nobody is told about a message that then failed to save.
 */
@Component
public class RealtimeNotifier {

    private static final String MESSAGES_QUEUE = "/queue/messages";
    private static final String RECEIPTS_QUEUE = "/queue/receipts";
    private static final String TO_DEVICE_QUEUE = "/queue/to-device";
    private static final String MEMBERSHIP_QUEUE = "/queue/membership";

    private final SimpMessagingTemplate messagingTemplate;

    public RealtimeNotifier(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    /** Recipients get the new message; so does the sender, which confirms it was saved. */
    @TransactionalEventListener
    public void onMessageSent(MessageSentEvent event) {
        event.recipientIds().forEach(recipientId -> sendTo(recipientId, MESSAGES_QUEUE, event.message()));
        sendTo(event.message().senderId(), MESSAGES_QUEUE, event.message());
    }

    @TransactionalEventListener
    public void onReceiptsChanged(ReceiptsChangedEvent event) {
        event.changes().forEach(change -> sendTo(change.senderId(), RECEIPTS_QUEUE, change.update()));
    }

    @TransactionalEventListener
    public void onKeyShareSent(ToDeviceSentEvent event) {
        sendTo(event.recipientId(), TO_DEVICE_QUEUE, event.message());
    }

    @TransactionalEventListener
    public void onMembershipChanged(MembershipChangedEvent event) {
        event.notifyUserIds().forEach(userId -> sendTo(userId, MEMBERSHIP_QUEUE, event.event()));
    }

    private void sendTo(UUID userId, String queue, Object payload) {
        messagingTemplate.convertAndSendToUser(userId.toString(), queue, payload);
    }
}
