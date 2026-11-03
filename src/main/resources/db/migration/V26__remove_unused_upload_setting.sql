-- Customers cannot upload files (a public chat must never store card photos), so this setting did nothing.
DELETE FROM app_setting WHERE setting_key = 'max_upload_mb';
