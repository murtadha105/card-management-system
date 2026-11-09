-- The daily limit of a card across ATM cash and purchases together, on top of the daily ATM limit.
ALTER TABLE card ADD COLUMN daily_total_limit DECIMAL(12,3) NOT NULL DEFAULT 1500.000 AFTER daily_atm_limit;
