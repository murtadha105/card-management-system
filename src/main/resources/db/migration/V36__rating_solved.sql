-- The customer rating becomes the question "Was your problem solved?": thumbs up or thumbs down, one optional line,
-- and (only after a thumbs down) an optional permission to be contacted.
-- Old star ratings are kept: 4 and 5 stars count as solved, 1 to 3 stars as not solved (the old "satisfied" line).
ALTER TABLE chat_rating ADD COLUMN solved TINYINT(1) NOT NULL DEFAULT 1 AFTER chat_id;
ALTER TABLE chat_rating ADD COLUMN contact_ok TINYINT(1) NOT NULL DEFAULT 0 AFTER comment;
-- When the Operations manager has contacted the customer who asked for it.
ALTER TABLE chat_rating ADD COLUMN contacted_at DATETIME NULL AFTER contact_ok;
UPDATE chat_rating SET solved = IF(stars >= 4, 1, 0) WHERE stars IS NOT NULL;
ALTER TABLE chat_rating DROP CHECK ck_rating_stars;
ALTER TABLE chat_rating DROP COLUMN stars;
ALTER TABLE chat_rating ALTER COLUMN solved DROP DEFAULT;
-- Permission to be contacted makes sense only for a thumbs down.
ALTER TABLE chat_rating ADD CONSTRAINT ck_rating_contact CHECK (contact_ok = 0 OR solved = 0);
ALTER TABLE chat_rating ADD CONSTRAINT ck_rating_contacted CHECK (contacted_at IS NULL OR contact_ok = 1);
