package com.cipherly.client.console;

import com.cipherly.common.conversation.ConversationDetails;
import com.cipherly.common.conversation.MemberDetails;
import com.cipherly.common.conversation.MemberRole;
import com.cipherly.common.message.DeliveryStatus;
import com.cipherly.common.message.MessageResponse;
import com.cipherly.common.message.ReceiptResponse;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Turns DTOs into the lines the console prints. */
public final class MessageFormatter {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter DATE_TIME =
            DateTimeFormatter.ofPattern("dd MMM HH:mm").withZone(ZoneId.systemDefault());

    /**
     * Someone else's: "[#12] 10:42 rahul: Did you push the code?  (reply to [#10])".
     * Your own, shown on the right, needs no name: "Yes, just now  (reply to [#12])  10:43 [#13]".
     */
    public String message(MessageResponse message, UUID myId) {
        String reply = message.replyToNumber() == null ? ""
                : "  (reply to " + messageNumber(message.replyToNumber()) + ")";
        String time = TIME.format(message.createdAt());
        if (isMine(message, myId)) {
            return message.content() + reply + "  " + time + " " + messageNumber(message.number());
        }
        return messageNumber(message.number()) + " " + time + " " + message.senderUsername() + ": "
                + message.content() + reply;
    }

    /** "[#12]": the message's number in its chat, which /reply and /info take. */
    public static String messageNumber(long number) {
        return "[#" + number + "]";
    }

    public boolean isMine(MessageResponse message, UUID myId) {
        return message.senderId().equals(myId);
    }

    /**
     * A message in a chat that isn't open. Example: "NewGroup1 › test: hoho  21:26". No message
     * number: it only means something inside that chat, so it is shown once the chat is opened.
     */
    public String notification(String chatTitle, MessageResponse message, UUID myId) {
        String sender = isMine(message, myId) ? "you" : message.senderUsername();
        return chatTitle + " › " + sender + ": " + message.content()
                + "  " + TIME.format(message.createdAt());
    }

    /** Example: "Rahul  (direct, 2 members)" */
    public String chatHeader(ConversationDetails chat) {
        String kind = chat.type().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        String postingMode = chat.onlyAdminsCanPost() ? ", admins only" : "";
        return chat.title() + "  (" + kind + ", " + chat.members().size() + " members" + postingMode + ")";
    }

    public String member(MemberDetails member) {
        String admin = member.role() == MemberRole.ADMIN ? "  [admin]" : "";
        return "  " + member.username() + " (" + member.name() + ")" + admin;
    }

    /** A live receipt line names at most this many people per status, then "+2". */
    static final int NAMES_SHOWN = 3;

    /**
     * Everyone's live receipts for one message, in one line. Direct chat: "✓✓ [#13] read by rahul".
     * Group: "✓✓ [#13] read by rahul, ravi · delivered to asha  (2 of 4 read)".
     */
    public String receiptSummary(long messageNumber, Map<String, DeliveryStatus> statuses, int recipients) {
        List<String> readers = namesWith(statuses, DeliveryStatus.READ);
        List<String> delivered = namesWith(statuses, DeliveryStatus.DELIVERED);
        List<String> parts = new ArrayList<>();
        if (!readers.isEmpty()) {
            parts.add("read by " + nameList(readers));
        }
        if (!delivered.isEmpty()) {
            parts.add("delivered to " + nameList(delivered));
        }
        String tick = readers.isEmpty() ? "✓ " : "✓✓ ";
        String count = recipients > 1 ? "  (" + readers.size() + " of " + recipients + " read)" : "";
        return tick + messageNumber(messageNumber) + " " + String.join(" · ", parts) + count;
    }

    private static List<String> namesWith(Map<String, DeliveryStatus> statuses, DeliveryStatus status) {
        return statuses.entrySet().stream().filter(entry -> entry.getValue() == status).map(Map.Entry::getKey).toList();
    }

    /** "rahul, ravi, asha +2" */
    private static String nameList(List<String> names) {
        String shown = String.join(", ", names.subList(0, Math.min(NAMES_SHOWN, names.size())));
        return names.size() > NAMES_SHOWN ? shown + " +" + (names.size() - NAMES_SHOWN) : shown;
    }

    /** The title over each group in /info: "Read by", "Delivered to" or "Not delivered yet". */
    public String receiptGroupTitle(DeliveryStatus status) {
        return switch (status) {
            case READ -> "Read by";
            case DELIVERED -> "Delivered to";
            case SENT -> "Not delivered yet";
        };
    }

    /** "    rahul  27 Dec 21:30": when they got there. Not-yet-delivered people have no time to show. */
    public String receipt(ReceiptResponse receipt) {
        String when = receipt.status() == DeliveryStatus.SENT ? "" : "  " + DATE_TIME.format(receipt.updatedAt());
        return "    " + receipt.username() + when;
    }
}
