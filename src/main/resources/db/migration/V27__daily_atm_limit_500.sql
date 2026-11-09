-- The daily ATM limit of a prepaid card is 500 BHD: new cards get it by default, existing cards are updated.
ALTER TABLE card ALTER COLUMN daily_atm_limit SET DEFAULT 500.000;
UPDATE card SET daily_atm_limit = 500.000 WHERE id > 0;
