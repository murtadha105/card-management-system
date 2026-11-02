-- A payment equal to the one just made (same card, merchant and amount) inside this window is refused as a duplicate.
INSERT INTO app_setting (setting_key, setting_value, description) VALUES
('duplicate_payment_seconds', '45', 'Seconds during which an identical payment is refused as a duplicate');
