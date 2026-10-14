-- Alerts for repeated failed verifications and repeated contact are future work, not part of this version
DELETE FROM app_setting WHERE setting_key IN ('verification_fail_alert', 'repeat_contact_alert');

ALTER TABLE notification
    MODIFY notif_type ENUM('REQUEST_CREATED','REQUEST_DECIDED','REQUEST_OVERDUE',
                           'ACCOUNT_LOCKED','ACCESS_REQUEST','CHAT_WAITING') NOT NULL;