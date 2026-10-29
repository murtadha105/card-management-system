-- The request reason and the decision reason are short texts, so VARCHAR(500) maps cleanly to the entity.
ALTER TABLE request MODIFY reason VARCHAR(500) NOT NULL;
ALTER TABLE request MODIFY decision_reason VARCHAR(500) NULL;