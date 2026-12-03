-- V20261202_1630__social_and_dating.sql
-- Migration for Social Explore, Squads, Waves, Bookmarks and Dating Discovery, Swipes, Matches, and User Blocks.

CREATE TABLE social_squads (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    category VARCHAR(100),
    creator_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    chat_room_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_social_squads_creator ON social_squads(creator_id);

CREATE TABLE social_squad_members (
    squad_id BIGINT NOT NULL REFERENCES social_squads(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (squad_id, user_id)
);
CREATE INDEX idx_social_squad_members_user ON social_squad_members(user_id);

CREATE TABLE social_waves (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_social_waves UNIQUE (user_id, target_user_id)
);
CREATE INDEX idx_social_waves_user ON social_waves(user_id);

CREATE TABLE social_bookmarks (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_social_bookmarks UNIQUE (user_id, target_user_id)
);
CREATE INDEX idx_social_bookmarks_user ON social_bookmarks(user_id);

CREATE TABLE dating_swipes (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    direction VARCHAR(32) NOT NULL CHECK (direction IN ('PASS', 'LIKE', 'SUPER_LIKE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dating_swipes UNIQUE (user_id, target_user_id)
);
CREATE INDEX idx_dating_swipes_user ON dating_swipes(user_id);
CREATE INDEX idx_dating_swipes_target ON dating_swipes(target_user_id);

CREATE TABLE dating_matches (
    id BIGSERIAL PRIMARY KEY,
    user_one_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user_two_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    chat_room_id BIGINT,
    matched_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_dating_matches_u1 ON dating_matches(user_one_id);
CREATE INDEX idx_dating_matches_u2 ON dating_matches(user_two_id);

CREATE TABLE user_blocks (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    blocked_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_blocks UNIQUE (user_id, blocked_user_id)
);
CREATE INDEX idx_user_blocks_user ON user_blocks(user_id);
