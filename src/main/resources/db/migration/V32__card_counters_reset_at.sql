-- The moment a card was last unblocked or unfrozen. The PIN and withdrawal rules count nothing from before it.
ALTER TABLE card ADD COLUMN counters_reset_at DATETIME(3) NULL;
