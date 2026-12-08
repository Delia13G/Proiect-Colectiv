-- V1__init_core.sql
-- Core schema owned by Dev 1: users, multi-lens profiles (PRO, SOCIAL, DATE),
-- profile photos, lenses, default dating preferences, password reset tokens, and media assets.

CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    first_name VARCHAR(100),
    last_name VARCHAR(100),
    email VARCHAR(255) NOT NULL UNIQUE,
    student_email VARCHAR(255) UNIQUE,
    phone VARCHAR(30),
    password_hash VARCHAR(255) NOT NULL,
    birth_date DATE,
    avatar_url VARCHAR(500),
    university VARCHAR(150),
    city VARCHAR(150),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    presence_status VARCHAR(32) NOT NULL DEFAULT 'OFFLINE',
    active_lens VARCHAR(32) NOT NULL DEFAULT 'SOCIAL',
    last_active_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE profiles (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    profile_type VARCHAR(32) NOT NULL CHECK (profile_type IN ('PRO', 'SOCIAL', 'DATE')),
    bio VARCHAR(1000),
    role VARCHAR(150),
    organization VARCHAR(200),
    occupation VARCHAR(150),
    vibe VARCHAR(300),
    domain VARCHAR(100),
    available_for_internship BOOLEAN NOT NULL DEFAULT FALSE,
    is_paused BOOLEAN NOT NULL DEFAULT FALSE,
    session_state VARCHAR(255),
    prompt_question VARCHAR(255),
    prompt_answer VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_profiles_user_type UNIQUE (user_id, profile_type)
);

CREATE INDEX idx_profiles_user_id ON profiles(user_id);
CREATE INDEX idx_profiles_type ON profiles(profile_type);

CREATE TABLE profile_skills (
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    skill VARCHAR(100) NOT NULL
);
CREATE INDEX idx_profile_skills_profile_id ON profile_skills(profile_id);

CREATE TABLE profile_interests (
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    interest VARCHAR(100) NOT NULL
);
CREATE INDEX idx_profile_interests_profile_id ON profile_interests(profile_id);

CREATE TABLE profile_faculties (
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    faculty VARCHAR(100) NOT NULL
);
CREATE INDEX idx_profile_faculties_profile_id ON profile_faculties(profile_id);

CREATE TABLE profile_links (
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    label VARCHAR(150) NOT NULL,
    url VARCHAR(500) NOT NULL
);
CREATE INDEX idx_profile_links_profile_id ON profile_links(profile_id);

CREATE TABLE profile_photos (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    media_asset_id VARCHAR(36),
    url VARCHAR(500) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_profile_photos_profile_id ON profile_photos(profile_id);

CREATE TABLE lenses (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    lens_type VARCHAR(32) NOT NULL CHECK (lens_type IN ('PRO', 'SOCIAL', 'DATE')),
    name VARCHAR(100) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_lenses_profile_name UNIQUE (profile_id, name)
);
CREATE INDEX idx_lenses_profile_id ON lenses(profile_id);

CREATE TABLE dating_preferences (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    min_age INTEGER NOT NULL DEFAULT 18,
    max_age INTEGER NOT NULL DEFAULT 30,
    max_distance_km INTEGER NOT NULL DEFAULT 50,
    verified_students_only BOOLEAN NOT NULL DEFAULT FALSE,
    same_university_only BOOLEAN NOT NULL DEFAULT FALSE,
    is_paused BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE dating_preference_interests (
    dating_preference_id BIGINT NOT NULL REFERENCES dating_preferences(id) ON DELETE CASCADE,
    interest VARCHAR(100) NOT NULL
);
CREATE INDEX idx_dating_pref_interests_pref_id ON dating_preference_interests(dating_preference_id);

CREATE TABLE password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_password_reset_tokens_user_id ON password_reset_tokens(user_id);

CREATE TABLE media_assets (
    id VARCHAR(36) PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    original_file_name VARCHAR(255) NOT NULL,
    mime_type VARCHAR(150) NOT NULL,
    kind VARCHAR(32) NOT NULL CHECK (kind IN ('IMAGE', 'AUDIO', 'FILE')),
    file_size BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_media_assets_owner_id ON media_assets(owner_id);
