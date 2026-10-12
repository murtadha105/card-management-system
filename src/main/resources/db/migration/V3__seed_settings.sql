-- Default rule and application settings (all editable by the System Admin)
INSERT INTO rule_setting (rule_code, attempt_limit, window_minutes, amount_percent) VALUES
('R1', 3, 60, NULL),
('R2', 3, 5,  NULL),
('R3', 2, 30, 80.00);

INSERT INTO app_setting (setting_key, setting_value, description) VALUES
('held_release_minutes',   '60',    'Minutes before a held payment is released automatically'),
('replacement_fee_bhd',    '5.500', 'Replacement card fee in BHD (free for fraud)'),
('response_target_hours',  '4',     'Target first response in working hours'),
('overdue_after_hours',    '12',    'A request is overdue after this many working hours'),
('login_lock_attempts',    '3',     'Failed sign-ins before an account locks'),
('login_lock_minutes',     '60',    'Window for counting failed sign-ins'),
('invite_link_hours',      '24',    'Validity of a staff invitation link'),
('reset_link_minutes',     '30',    'Validity of a password reset link'),
('verification_fail_alert','3',     'Failed verifications per customer in 24 h that alert Fraud'),
('max_upload_mb',          '10',    'Maximum size of an uploaded document in MB'),
('repeat_contact_alert',   '3',     'Contacts in 24 h that trigger the repeated contact alert (optional)');
