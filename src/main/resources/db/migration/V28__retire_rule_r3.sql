-- R3 is retired: the daily ATM limit now declines the withdrawal and the card stays active.
-- The row stays so that old block_event records keep their rule label.
UPDATE rule_setting SET is_active = FALSE WHERE rule_code = 'R3';
