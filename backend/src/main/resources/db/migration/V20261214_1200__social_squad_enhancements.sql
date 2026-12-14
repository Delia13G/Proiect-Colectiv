-- V20261214_1200__social_squad_enhancements.sql
-- Adauga imagine si tag-uri pe social_squads pentru a acoperi complet modelul din SocialGroupsView / useSocialStore.

ALTER TABLE social_squads
    ADD COLUMN image_url VARCHAR(500);

CREATE TABLE social_squad_tags (
    squad_id BIGINT NOT NULL REFERENCES social_squads(id) ON DELETE CASCADE,
    tag VARCHAR(100) NOT NULL
);

CREATE INDEX idx_social_squad_tags_squad ON social_squad_tags(squad_id);