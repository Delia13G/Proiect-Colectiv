-- V20261213_2200__chat_module.sql
-- Unified Multi-Lens Chat schema: conversations, participants, messages, attachments, reactions.

CREATE TABLE conversations (
    id BIGSERIAL PRIMARY KEY,
    lens VARCHAR(32) NOT NULL CHECK (lens IN ('PRO', 'SOCIAL', 'DATE')),
    is_group BOOLEAN NOT NULL DEFAULT FALSE,
    direct_key VARCHAR(120),
    name VARCHAR(150),
    description VARCHAR(1000),
    avatar_url VARCHAR(500),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    last_message_id BIGINT,
    last_message_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE UNIQUE INDEX uq_conversations_direct_key
    ON conversations(direct_key)
    WHERE direct_key IS NOT NULL;
CREATE INDEX idx_conversations_lens_last_msg
    ON conversations(lens, last_message_at DESC NULLS LAST);

CREATE TABLE conversation_participants (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(16) NOT NULL DEFAULT 'MEMBER' CHECK (role IN ('ADMIN', 'MEMBER')),
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    is_muted BOOLEAN NOT NULL DEFAULT FALSE,
    manual_unread BOOLEAN NOT NULL DEFAULT FALSE,
    last_read_message_id BIGINT,
    last_read_at TIMESTAMPTZ,
    cleared_at TIMESTAMPTZ,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_conversation_participant UNIQUE (conversation_id, user_id)
);

CREATE INDEX idx_conv_participants_user_id ON conversation_participants(user_id);
CREATE INDEX idx_conv_participants_conv_id ON conversation_participants(conversation_id);

CREATE TABLE messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
    sender_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(24) NOT NULL CHECK (type IN ('TEXT', 'IMAGE', 'AUDIO', 'FILE', 'ATTACHMENTS')),
    body TEXT,
    reply_to_id BIGINT REFERENCES messages(id) ON DELETE SET NULL,
    audio_duration INTEGER,
    audio_waveform VARCHAR(500),
    is_edited BOOLEAN NOT NULL DEFAULT FALSE,
    edited_at TIMESTAMPTZ,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_messages_conv_created ON messages(conversation_id, id DESC);
CREATE INDEX idx_messages_sender_id ON messages(sender_id);

CREATE TABLE message_attachments (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    media_asset_id VARCHAR(36) REFERENCES media_assets(id) ON DELETE SET NULL,
    url VARCHAR(500) NOT NULL,
    kind VARCHAR(16) NOT NULL CHECK (kind IN ('IMAGE', 'AUDIO', 'FILE')),
    file_name VARCHAR(255),
    file_size BIGINT,
    mime_type VARCHAR(150),
    width INTEGER,
    height INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX idx_message_attachments_msg_id ON message_attachments(message_id);

CREATE TABLE message_reactions (
    id BIGSERIAL PRIMARY KEY,
    message_id BIGINT NOT NULL REFERENCES messages(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    emoji VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_message_reaction_user UNIQUE (message_id, user_id)
);

CREATE INDEX idx_message_reactions_msg_id ON message_reactions(message_id);