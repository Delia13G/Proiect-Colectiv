-- V20261212_2100__profile_enhancements.sql
-- Extinde users, profiles, profile_photos, profile_links si adauga profile_prompts.

ALTER TABLE users
    ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE profiles
    ADD COLUMN avatar_override_url VARCHAR(500),
    ADD COLUMN availability VARCHAR(50),
    ADD COLUMN looking_for VARCHAR(50),
    ADD COLUMN show_university BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE profile_photos
    ADD COLUMN caption VARCHAR(100);

ALTER TABLE profile_links
    ALTER COLUMN url TYPE VARCHAR(2048);

CREATE TABLE profile_prompts (
    id BIGSERIAL PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profiles(id) ON DELETE CASCADE,
    question VARCHAR(255) NOT NULL,
    answer VARCHAR(500) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX idx_profile_prompts_profile_id ON profile_prompts(profile_id);

-- Migreaza prompt-ul unic existent (daca exista) in noua tabela
INSERT INTO profile_prompts (profile_id, question, answer, sort_order)
SELECT id, prompt_question, prompt_answer, 0
FROM profiles
WHERE prompt_question IS NOT NULL
  AND BTRIM(prompt_question) <> ''
  AND prompt_answer IS NOT NULL
  AND BTRIM(prompt_answer) <> '';

-- Sincronizeaza availability pentru profilurile PRO deja marcate available_for_internship = TRUE
UPDATE profiles
SET availability = 'open-to-internships'
WHERE profile_type = 'PRO'
  AND available_for_internship = TRUE
  AND availability IS NULL;