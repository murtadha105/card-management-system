-- Public references (the ids shown to staff and used in links). Seed rows get fixed values;
-- every new row gets a random reference from the column default, so nobody has to type one.

-- Wallets: replace sequential test values
UPDATE wallet SET wallet_ref = 'WLT-48271950' WHERE wallet_ref = 'WLT-0001';
UPDATE wallet SET wallet_ref = 'WLT-90316482' WHERE wallet_ref = 'WLT-0002';
UPDATE wallet SET wallet_ref = 'WLT-27594013' WHERE wallet_ref = 'WLT-0003';
UPDATE wallet SET wallet_ref = 'WLT-65038274' WHERE wallet_ref = 'WLT-0004';
UPDATE wallet SET wallet_ref = 'WLT-13759826' WHERE wallet_ref = 'WLT-0005';
UPDATE wallet SET wallet_ref = 'WLT-82406139' WHERE wallet_ref = 'WLT-0006';

-- Cards: new public reference column (the numeric id stays internal)
ALTER TABLE card ADD COLUMN card_ref VARCHAR(20) NULL AFTER id;

UPDATE card SET card_ref = 'CRD-3091574208' WHERE last4 = '1001';
UPDATE card SET card_ref = 'CRD-7620485139' WHERE last4 = '1002';
UPDATE card SET card_ref = 'CRD-1289340765' WHERE last4 = '1003';
UPDATE card SET card_ref = 'CRD-5864192037' WHERE last4 = '1004';
UPDATE card SET card_ref = 'CRD-9437016852' WHERE last4 = '1005';
UPDATE card SET card_ref = 'CRD-2571839604' WHERE last4 = '1006';

ALTER TABLE card
    MODIFY card_ref VARCHAR(20) NOT NULL
        DEFAULT (CONCAT('CRD-', LPAD(CAST(FLOOR(RAND() * 10000000000) AS UNSIGNED), 10, '0'))),
    ADD CONSTRAINT uq_card_ref UNIQUE (card_ref);

-- Random defaults for the references that already exist (8 digits for display only, 10 or more when used in links)
ALTER TABLE wallet MODIFY wallet_ref VARCHAR(30) NOT NULL
    DEFAULT (CONCAT('WLT-', LPAD(CAST(FLOOR(RAND() * 100000000) AS UNSIGNED), 8, '0')));
ALTER TABLE card_transaction MODIFY tx_reference VARCHAR(30) NOT NULL
    DEFAULT (CONCAT('TXN-', LPAD(CAST(FLOOR(RAND() * 100000000) AS UNSIGNED), 8, '0')));
ALTER TABLE customer MODIFY customer_ref CHAR(12) NOT NULL
    DEFAULT (CAST(CAST(100000000000 + FLOOR(RAND() * 900000000000) AS UNSIGNED) AS CHAR));
ALTER TABLE request MODIFY request_no VARCHAR(20) NOT NULL
    DEFAULT (CONCAT('REQ-', LPAD(CAST(FLOOR(RAND() * 10000000000) AS UNSIGNED), 10, '0')));
ALTER TABLE chat_session MODIFY chat_number VARCHAR(30) NOT NULL
    DEFAULT (CONCAT('CHT-', LPAD(CAST(FLOOR(RAND() * 10000000000) AS UNSIGNED), 10, '0')));
