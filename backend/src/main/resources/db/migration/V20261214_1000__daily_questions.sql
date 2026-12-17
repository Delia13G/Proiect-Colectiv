-- V20261214_1000__daily_questions.sql
-- Multi-lens Daily Question pool, per-user daily assignments, answers, and community answer likes.

CREATE TABLE daily_questions (
    id VARCHAR(64) PRIMARY KEY,
    lens VARCHAR(32) NOT NULL CHECK (lens IN ('PRO', 'SOCIAL', 'DATE')),
    question_type VARCHAR(32) NOT NULL CHECK (question_type IN ('multiple_choice', 'open_text')),
    prompt VARCHAR(500) NOT NULL,
    subtitle VARCHAR(500),
    placeholder VARCHAR(300),
    min_length INTEGER NOT NULL DEFAULT 3,
    max_length INTEGER NOT NULL DEFAULT 240,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_daily_questions_lens_active ON daily_questions(lens, active);

CREATE TABLE daily_question_options (
    id VARCHAR(64) PRIMARY KEY,
    question_id VARCHAR(64) NOT NULL REFERENCES daily_questions(id) ON DELETE CASCADE,
    label VARCHAR(255) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX idx_daily_question_options_q ON daily_question_options(question_id);

CREATE TABLE daily_question_assignments (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    lens VARCHAR(32) NOT NULL CHECK (lens IN ('PRO', 'SOCIAL', 'DATE')),
    assigned_date DATE NOT NULL,
    question_id VARCHAR(64) NOT NULL REFERENCES daily_questions(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dq_assignment_user_lens_date UNIQUE (user_id, lens, assigned_date)
);

CREATE INDEX idx_dq_assignments_user_lens ON daily_question_assignments(user_id, lens);

CREATE TABLE daily_question_answers (
    id BIGSERIAL PRIMARY KEY,
    question_id VARCHAR(64) NOT NULL REFERENCES daily_questions(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    option_id VARCHAR(64) REFERENCES daily_question_options(id) ON DELETE SET NULL,
    answer_text VARCHAR(500),
    answered_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dq_answer_question_user UNIQUE (question_id, user_id)
);

CREATE INDEX idx_dq_answers_question ON daily_question_answers(question_id);
CREATE INDEX idx_dq_answers_user ON daily_question_answers(user_id);

CREATE TABLE daily_question_answer_likes (
    id BIGSERIAL PRIMARY KEY,
    answer_id BIGINT NOT NULL REFERENCES daily_question_answers(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_dq_answer_like UNIQUE (answer_id, user_id)
);

CREATE INDEX idx_dq_answer_likes_answer ON daily_question_answer_likes(answer_id);

-- Initial question pool (4 PRO, 4 SOCIAL, 4 DATE)
INSERT INTO daily_questions (id, lens, question_type, prompt, subtitle, placeholder, min_length, max_length) VALUES
('pro-q-1', 'PRO', 'multiple_choice', 'How do you usually kick off a new team project?', 'See how other students approach day one of a build.', NULL, 3, 240),
('pro-q-2', 'PRO', 'open_text', 'What is one dev tool or shortcut you wish you had learned earlier?', 'IDE trick, CLI command, browser extension, or debugging habit.', 'Share the tool or shortcut that saves you the most time...', 3, 220),
('pro-q-3', 'PRO', 'multiple_choice', 'What kind of side project would you join this semester?', 'Helps match you with teammates looking for the same momentum.', NULL, 3, 240),
('pro-q-4', 'PRO', 'open_text', 'What technical topic are you actively leveling up in right now?', 'Could be a framework, systems concept, security, or math area.', 'E.g. distributed systems, Vue + TypeScript, CTF challenges...', 3, 220),

('social-q-1', 'SOCIAL', 'open_text', 'What is one underrated spot in town every student should check out?', 'A cozy café, study corner, park bench, or late-night food spot.', 'Share your go-to spot and why it is worth visiting...', 3, 240),
('social-q-2', 'SOCIAL', 'multiple_choice', 'How do you prefer to spend a free Friday evening?', 'Find people on the same weekend wavelength.', NULL, 3, 240),
('social-q-3', 'SOCIAL', 'open_text', 'What hobby or activity have you been wanting to try with new people?', 'Great way to spark a group plan this week.', 'E.g. bouldering, weekend hikes, cooking night, photography...', 3, 220),
('social-q-4', 'SOCIAL', 'multiple_choice', 'Which group plan are you most likely to say yes to last-minute?', 'No overplanning required.', NULL, 3, 240),

('date-q-1', 'DATE', 'multiple_choice', 'What is your ideal low-pressure first date?', 'Your vibe helps spark better icebreakers.', NULL, 3, 240),
('date-q-2', 'DATE', 'open_text', 'What is an instant green flag for you on a first conversation?', 'Keep it honest, fun, or unexpectedly specific.', 'Write what immediately puts you at ease...', 3, 220),
('date-q-3', 'DATE', 'multiple_choice', 'How do you like to move from matching to actually meeting?', 'Everyone has a different pace.', NULL, 3, 240),
('date-q-4', 'DATE', 'open_text', 'What is a small everyday thing that instantly makes your day better?', 'A tiny detail that says a lot about your energy.', 'E.g. sunny morning walk, good playlist, homemade pasta...', 3, 220);

INSERT INTO daily_question_options (id, question_id, label, sort_order) VALUES
('pro-1-a', 'pro-q-1', 'Architecture & database schema first', 0),
('pro-1-b', 'pro-q-1', 'Quick clickable prototype to validate', 1),
('pro-1-c', 'pro-q-1', 'Split tasks & lock down Git workflow', 2),
('pro-1-d', 'pro-q-1', 'Research libraries & benchmarks first', 3),

('pro-3-a', 'pro-q-3', 'AI / LLM agents & automation', 0),
('pro-3-b', 'pro-q-3', 'Full-stack web or mobile SaaS', 1),
('pro-3-c', 'pro-q-3', 'Hackathon weekend sprint', 2),
('pro-3-d', 'pro-q-3', 'Open-source tool or dev library', 3),

('soc-2-a', 'social-q-2', 'Board games or trivia with a small group', 0),
('soc-2-b', 'social-q-2', 'Live music, pub, or city walk', 1),
('soc-2-c', 'social-q-2', 'Sports match (padel, gym, running)', 2),
('soc-2-d', 'social-q-2', 'Movie night or gaming session', 3),

('soc-4-a', 'social-q-4', 'Spontaneous coffee or brunch', 0),
('soc-4-b', 'social-q-4', 'Day trip or hike outside the city', 1),
('soc-4-c', 'social-q-4', 'Co-working / study sprint at a café', 2),
('soc-4-d', 'social-q-4', 'Late-night street food run', 3),

('date-1-a', 'date-q-1', 'Specialty coffee & a long walk', 0),
('date-1-b', 'date-q-1', 'Board games or bowling night', 1),
('date-1-c', 'date-q-1', 'Street food market & live music', 2),
('date-1-d', 'date-q-1', 'Spontaneous bookstore + dessert', 3),

('date-3-a', 'date-q-3', 'Chat for a day or two, then grab coffee', 0),
('date-3-b', 'date-q-3', 'Meet pretty quickly — better vibes in person', 1),
('date-3-c', 'date-q-3', 'Talk for about a week first', 2),
('date-3-d', 'date-q-3', 'Voice notes or quick call before meeting', 3);