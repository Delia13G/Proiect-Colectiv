-- V20261203_1100__pro_and_notifications.sql
-- Dev 2 schema: PRO Lens (projects, project members, opportunities, applications, connections)
-- and Cross-Lens Notifications.

CREATE TABLE pro_projects (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(100) NOT NULL,
    description VARCHAR(2000),
    icon VARCHAR(32),
    progress INTEGER NOT NULL DEFAULT 0 CHECK (progress >= 0 AND progress <= 100),
    due_date DATE,
    due_soon_override BOOLEAN NOT NULL DEFAULT FALSE,
    conversation_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_pro_projects_owner_id ON pro_projects(owner_id);

CREATE TABLE pro_project_members (
    id BIGSERIAL PRIMARY KEY,
    project_id BIGINT NOT NULL REFERENCES pro_projects(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(100) NOT NULL DEFAULT 'MEMBER',
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_pro_project_member UNIQUE (project_id, user_id)
);
CREATE INDEX idx_pro_project_members_project_id ON pro_project_members(project_id);
CREATE INDEX idx_pro_project_members_user_id ON pro_project_members(user_id);

CREATE TABLE pro_opportunities (
    id BIGSERIAL PRIMARY KEY,
    author_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(100) NOT NULL,
    description VARCHAR(3000) NOT NULL,
    organization VARCHAR(200),
    domain VARCHAR(100),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_pro_opportunities_author_id ON pro_opportunities(author_id);
CREATE INDEX idx_pro_opportunities_active_created ON pro_opportunities(is_active, created_at DESC);

CREATE TABLE pro_opportunity_tags (
    opportunity_id BIGINT NOT NULL REFERENCES pro_opportunities(id) ON DELETE CASCADE,
    tag VARCHAR(100) NOT NULL
);
CREATE INDEX idx_pro_opportunity_tags_opp_id ON pro_opportunity_tags(opportunity_id);

CREATE TABLE pro_opportunity_applications (
    id BIGSERIAL PRIMARY KEY,
    opportunity_id BIGINT NOT NULL REFERENCES pro_opportunities(id) ON DELETE CASCADE,
    applicant_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message VARCHAR(2000),
    resume_media_id VARCHAR(36),
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'SHORTLISTED', 'ACCEPTED', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_pro_opp_application UNIQUE (opportunity_id, applicant_id)
);
CREATE INDEX idx_pro_opp_apps_opportunity_id ON pro_opportunity_applications(opportunity_id);
CREATE INDEX idx_pro_opp_apps_applicant_id ON pro_opportunity_applications(applicant_id);

CREATE TABLE pro_connections (
    id BIGSERIAL PRIMARY KEY,
    requester_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    target_profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    pitch_message VARCHAR(1000) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED')),
    conversation_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    responded_at TIMESTAMPTZ,
    CONSTRAINT uq_pro_connections_pair UNIQUE (requester_id, target_user_id)
);
CREATE INDEX idx_pro_connections_requester ON pro_connections(requester_id, status);
CREATE INDEX idx_pro_connections_target ON pro_connections(target_user_id, status);

CREATE TABLE notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lens VARCHAR(32) NOT NULL CHECK (lens IN ('PRO', 'SOCIAL', 'DATE')),
    type VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body VARCHAR(1000) NOT NULL,
    reference_id VARCHAR(100),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_notifications_user_lens_read ON notifications(user_id, lens, is_read);
CREATE INDEX idx_notifications_user_created ON notifications(user_id, created_at DESC);
