-- The overdue and response times are counted in calendar hours, not working hours.
UPDATE app_setting SET description = 'Target first response in hours' WHERE setting_key = 'response_target_hours';
UPDATE app_setting SET description = 'A request is overdue after this many hours' WHERE setting_key = 'overdue_after_hours';
