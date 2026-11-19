-- "Clear all" hides the lines of a staff member instead of deleting them, so the feeder does not write them again.
ALTER TABLE notification ADD COLUMN cleared TINYINT(1) NOT NULL DEFAULT 0 AFTER is_read;
