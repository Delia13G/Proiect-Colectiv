-- V20261214_1500__demo_social_and_daily_seed.sql
-- Dev-only demo seed for Social Squads (with linked group chats) and Daily Question community answers.

DO $$
DECLARE
    u1 BIGINT;
    u2 BIGINT;
    u3 BIGINT;
    conv_id BIGINT;
    sq_id BIGINT;
    ans_id BIGINT;
BEGIN
    SELECT id INTO u1 FROM users ORDER BY id ASC LIMIT 1 OFFSET 0;
    SELECT id INTO u2 FROM users ORDER BY id ASC LIMIT 1 OFFSET 1;
    SELECT id INTO u3 FROM users ORDER BY id ASC LIMIT 1 OFFSET 2;

    IF u1 IS NULL THEN
        RETURN;
    END IF;

    -- 1. Seed demo Social Squads if none exist yet
    IF NOT EXISTS (SELECT 1 FROM social_squads) THEN
        -- Squad 1: UBB CS Study Group
        INSERT INTO conversations (lens, is_group, name, description, created_by)
        VALUES ('SOCIAL', TRUE, 'UBB CS Study Squad', 'Exam prep, lab notes, and algorithm walkthroughs.', u1)
        RETURNING id INTO conv_id;

        INSERT INTO conversation_participants (conversation_id, user_id, role)
        VALUES (conv_id, u1, 'ADMIN') ON CONFLICT DO NOTHING;
        IF u2 IS NOT NULL THEN
            INSERT INTO conversation_participants (conversation_id, user_id, role)
            VALUES (conv_id, u2, 'MEMBER') ON CONFLICT DO NOTHING;
        END IF;

        INSERT INTO social_squads (name, description, category, creator_id, chat_room_id)
        VALUES ('UBB CS Study Squad', 'Exam prep, lab notes, and algorithm walkthroughs.', 'Academic', u1, conv_id)
        RETURNING id INTO sq_id;

        INSERT INTO social_squad_members (squad_id, user_id) VALUES (sq_id, u1) ON CONFLICT DO NOTHING;
        IF u2 IS NOT NULL THEN
            INSERT INTO social_squad_members (squad_id, user_id) VALUES (sq_id, u2) ON CONFLICT DO NOTHING;
        END IF;
        INSERT INTO social_squad_tags (squad_id, tag) VALUES (sq_id, 'UBB'), (sq_id, 'Algorithms'), (sq_id, 'Study');

        -- Squad 2: Cluj Padel & Running
        INSERT INTO conversations (lens, is_group, name, description, created_by)
        VALUES ('SOCIAL', TRUE, 'Cluj Padel & Running', 'Casual padel doubles and evening runs in Central Park.', COALESCE(u2, u1))
        RETURNING id INTO conv_id;

        INSERT INTO conversation_participants (conversation_id, user_id, role)
        VALUES (conv_id, COALESCE(u2, u1), 'ADMIN') ON CONFLICT DO NOTHING;

        INSERT INTO social_squads (name, description, category, creator_id, chat_room_id)
        VALUES ('Cluj Padel & Running', 'Casual padel doubles and evening runs in Central Park.', 'Sports', COALESCE(u2, u1), conv_id)
        RETURNING id INTO sq_id;

        INSERT INTO social_squad_members (squad_id, user_id) VALUES (sq_id, COALESCE(u2, u1)) ON CONFLICT DO NOTHING;
        INSERT INTO social_squad_tags (squad_id, tag) VALUES (sq_id, 'Padel'), (sq_id, 'Running'), (sq_id, 'Cluj');

        -- Squad 3: Hackathon Builders
        INSERT INTO conversations (lens, is_group, name, description, created_by)
        VALUES ('SOCIAL', TRUE, 'Hackathon Builders Cluj', 'Find teammates for weekend hackathons and side projects.', COALESCE(u3, u1))
        RETURNING id INTO conv_id;

        INSERT INTO conversation_participants (conversation_id, user_id, role)
        VALUES (conv_id, COALESCE(u3, u1), 'ADMIN') ON CONFLICT DO NOTHING;

        INSERT INTO social_squads (name, description, category, creator_id, chat_room_id)
        VALUES ('Hackathon Builders Cluj', 'Find teammates for weekend hackathons and side projects.', 'Tech', COALESCE(u3, u1), conv_id)
        RETURNING id INTO sq_id;

        INSERT INTO social_squad_members (squad_id, user_id) VALUES (sq_id, COALESCE(u3, u1)) ON CONFLICT DO NOTHING;
        INSERT INTO social_squad_tags (squad_id, tag) VALUES (sq_id, 'Hackathon'), (sq_id, 'Vue'), (sq_id, 'Quarkus');
    END IF;

    -- 2. Seed Daily Question community answers & poll votes so demo users immediately see activity
    INSERT INTO daily_question_answers (question_id, user_id, option_id)
    VALUES
        ('pro-q-1', u1, 'pro-1-b'),
        ('social-q-2', u1, 'soc-2-b'),
        ('date-q-1', u1, 'date-1-a')
    ON CONFLICT (question_id, user_id) DO NOTHING;

    INSERT INTO daily_question_answers (question_id, user_id, answer_text)
    VALUES
        ('pro-q-2', u1, 'git bisect + interactive rebase saved us hours before the sprint demo.'),
        ('social-q-1', u1, 'Cetatuia steps right before sunset on a weekday — great view and super chill.'),
        ('date-q-2', u1, 'Actually remembering a tiny detail from earlier in the conversation.')
    ON CONFLICT (question_id, user_id) DO NOTHING;

    IF u2 IS NOT NULL THEN
        INSERT INTO daily_question_answers (question_id, user_id, option_id)
        VALUES
            ('pro-q-1', u2, 'pro-1-a'),
            ('social-q-2', u2, 'soc-2-c'),
            ('date-q-1', u2, 'date-1-b')
        ON CONFLICT (question_id, user_id) DO NOTHING;

        INSERT INTO daily_question_answers (question_id, user_id, answer_text)
        VALUES
            ('pro-q-2', u2, 'Multi-cursor editing in VS Code and PostgreSQL EXPLAIN ANALYZE.'),
            ('social-q-1', u2, 'Upstairs quiet corner at a specialty coffee shop on Eroilor for morning study.'),
            ('date-q-2', u2, 'Dry humor, zero ego, and curiosity about niche hobbies.')
        ON CONFLICT (question_id, user_id) DO NOTHING;

        SELECT id INTO ans_id FROM daily_question_answers WHERE question_id = 'social-q-1' AND user_id = u1;
        IF ans_id IS NOT NULL THEN
            INSERT INTO daily_question_answer_likes (answer_id, user_id)
            VALUES (ans_id, u2) ON CONFLICT DO NOTHING;
        END IF;
    END IF;
END $$;