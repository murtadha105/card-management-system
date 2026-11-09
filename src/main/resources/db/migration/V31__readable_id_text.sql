-- A readable copy of each id for people looking at the tables. VIRTUAL: it takes no storage and the keys stay BINARY(16).
-- A table that already has the column is skipped.

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'staff_account' AND column_name = 'id_text') = 0,
    'ALTER TABLE `staff_account` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'customer' AND column_name = 'id_text') = 0,
    'ALTER TABLE `customer` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'wallet' AND column_name = 'id_text') = 0,
    'ALTER TABLE `wallet` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'card' AND column_name = 'id_text') = 0,
    'ALTER TABLE `card` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'card_transaction' AND column_name = 'id_text') = 0,
    'ALTER TABLE `card_transaction` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'held_payment' AND column_name = 'id_text') = 0,
    'ALTER TABLE `held_payment` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'chat_session' AND column_name = 'id_text') = 0,
    'ALTER TABLE `chat_session` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'request' AND column_name = 'id_text') = 0,
    'ALTER TABLE `request` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'access_request' AND column_name = 'id_text') = 0,
    'ALTER TABLE `access_request` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'chat_document' AND column_name = 'id_text') = 0,
    'ALTER TABLE `chat_document` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = 'notification' AND column_name = 'id_text') = 0,
    'ALTER TABLE `notification` ADD COLUMN id_text CHAR(36) GENERATED ALWAYS AS (BIN_TO_UUID(id)) VIRTUAL AFTER id', 'SELECT 1');
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
