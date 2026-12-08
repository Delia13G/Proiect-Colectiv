-- V2__dev_seed_data.sql (loaded only in %dev profile)
-- Canonical LensType seed data: PRO, SOCIAL, DATE (replaces legacy Data/Friends/Jobs).
-- Demo password for all seed accounts: DemoPass123! (BCrypt)

INSERT INTO users (username, first_name, last_name, email, student_email, password_hash, birth_date, university, city, latitude, longitude, presence_status, active_lens)
VALUES
    ('andreea.ionescu', 'Andreea', 'Ionescu', 'andreea@example.com', 'andreea@stud.ubbcluj.ro', '$2a$10$tduApPm9nl0WMGyvu74theISOjG3nanmFwaUr1xCqMdXF1ueLcH56', '2005-03-14', 'UBB', 'Cluj-Napoca', 46.7712, 23.6236, 'ONLINE', 'PRO'),
    ('vlad.georgescu', 'Vlad', 'Georgescu', 'vlad@example.com', 'vlad@stud.utcluj.ro', '$2a$10$tduApPm9nl0WMGyvu74theISOjG3nanmFwaUr1xCqMdXF1ueLcH56', '2004-07-21', 'UTCN', 'Cluj-Napoca', 46.7690, 23.5890, 'ONLINE', 'SOCIAL'),
    ('elena.radu', 'Elena', 'Radu', 'elena@example.com', 'elena@stud.ubbcluj.ro', '$2a$10$tduApPm9nl0WMGyvu74theISOjG3nanmFwaUr1xCqMdXF1ueLcH56', '2006-01-10', 'UBB', 'Cluj-Napoca', 46.7750, 23.5950, 'AWAY', 'DATE');

-- Initialize all 3 canonical lens profiles (PRO, SOCIAL, DATE) for each seeded user
INSERT INTO profiles (user_id, profile_type, bio, role, organization, occupation, vibe, domain, available_for_internship)
SELECT u.id, 'PRO', 'Building full-stack web apps and design systems.', 'Junior Software Engineer', u.university, 'Computer Science', NULL, 'it', TRUE
FROM users u;

INSERT INTO profiles (user_id, profile_type, bio, role, occupation, vibe)
SELECT u.id, 'SOCIAL', 'Always up for specialty coffee, hackathons, and weekend hikes around Cluj.', 'CS & Design', 'Student', 'Looking for study buddies & coffee before exam week'
FROM users u;

INSERT INTO profiles (user_id, profile_type, bio, occupation, prompt_question, prompt_answer)
SELECT u.id, 'DATE', 'Coffee lover, music addict, and weekend explorer.', 'Student', 'Ideal Sunday', 'Matcha in the morning, gallery walk, and cooking pasta.'
FROM users u;

-- Initialize canonical lenses per profile
INSERT INTO lenses (profile_id, lens_type, name, active)
SELECT p.id, p.profile_type, p.profile_type, TRUE
FROM profiles p;

-- Initialize default dating preferences per user
INSERT INTO dating_preferences (user_id, min_age, max_age, max_distance_km, verified_students_only, same_university_only, is_paused)
SELECT u.id, 18, 30, 50, FALSE, FALSE, FALSE
FROM users u;
