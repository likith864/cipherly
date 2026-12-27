-- Messages get a number within their chat (1, 2, 3...), which is what people see and type in
-- /reply and /info. The id stays the message's identity everywhere else.

ALTER TABLE conversations ADD COLUMN message_count BIGINT DEFAULT 0 NOT NULL;
ALTER TABLE messages ADD COLUMN message_number BIGINT;
ALTER TABLE messages ADD COLUMN reply_to_number BIGINT;

-- Number the messages that already exist, per chat, in the order they were sent.
UPDATE messages m
SET message_number = (SELECT COUNT(*) FROM messages earlier
                      WHERE earlier.conversation_id = m.conversation_id AND earlier.id <= m.id);

-- A reply shows the number of the message it answers, so copy it once instead of looking it up on every read.
UPDATE messages m
SET reply_to_number = (SELECT target.message_number FROM messages target WHERE target.id = m.reply_to_id)
WHERE m.reply_to_id IS NOT NULL;

UPDATE conversations c
SET message_count = (SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id);

ALTER TABLE messages ALTER COLUMN message_number SET NOT NULL;

-- The safety net: two messages in one chat can never share a number, whatever the code does.
ALTER TABLE messages ADD CONSTRAINT uq_messages_conversation_number UNIQUE (conversation_id, message_number);
