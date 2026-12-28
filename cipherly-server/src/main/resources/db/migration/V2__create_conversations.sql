CREATE TABLE conversations (
    id                    UUID                        NOT NULL PRIMARY KEY,
    type                  VARCHAR(20)                 NOT NULL,
    name                  VARCHAR(100),
    only_admins_can_post  BOOLEAN                     NOT NULL,
    -- Both user ids, sorted, for direct chats only. The unique constraint stops duplicate direct chats.
    direct_key            VARCHAR(80),
    created_at            TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    last_activity_at      TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_conversations_direct_key UNIQUE (direct_key)
);

CREATE TABLE conversation_members (
    id              UUID                        NOT NULL PRIMARY KEY,
    conversation_id UUID                        NOT NULL REFERENCES conversations (id),
    user_id         UUID                        NOT NULL REFERENCES users (id),
    role            VARCHAR(10)                 NOT NULL,
    joined_at       TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_conversation_members UNIQUE (conversation_id, user_id)
);

CREATE INDEX ix_conversation_members_user ON conversation_members (user_id);
