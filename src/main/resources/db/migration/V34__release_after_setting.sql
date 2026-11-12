-- A request that a colleague opened and left can be released back to the team after this many minutes.
INSERT INTO app_setting (setting_key, setting_value, description) VALUES
('release_after_minutes', '60', 'Minutes after which a request opened by a colleague can be released to the team');
