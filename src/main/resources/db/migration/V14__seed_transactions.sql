-- Test transactions (fake data). Times are relative to when the migration runs.
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-58210473', 'PURCHASE', 12.500, 'SUCCESSFUL', 'Talabat', NULL, NOW(3) - INTERVAL 3 HOUR FROM card WHERE last4 = '1001';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-90137264', 'ATM_WITHDRAWAL', 100.000, 'SUCCESSFUL', NULL, 'ATM-BH-014', NOW(3) - INTERVAL 2 HOUR FROM card WHERE last4 = '1001';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-34701589', 'PURCHASE', 45.000, 'SUCCESSFUL', 'Carrefour', NULL, NOW(3) - INTERVAL 1 DAY FROM card WHERE last4 = '1001';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-71925836', 'PURCHASE', 20.000, 'SUCCESSFUL', 'Costa Coffee', NULL, NOW(3) - INTERVAL 5 HOUR FROM card WHERE last4 = '1002';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-26483910', 'ATM_WITHDRAWAL', 200.000, 'SUCCESSFUL', NULL, 'ATM-BH-021', NOW(3) - INTERVAL 2 DAY FROM card WHERE last4 = '1003';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-83052174', 'ATM_WITHDRAWAL', 200.000, 'SUCCESSFUL', NULL, 'ATM-BH-021', NOW(3) - INTERVAL 2 DAY + INTERVAL 10 MINUTE FROM card WHERE last4 = '1003';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-60498237', 'PURCHASE', 15.000, 'SUCCESSFUL', 'Jarir Bookstore', NULL, NOW(3) - INTERVAL 1 DAY FROM card WHERE last4 = '1004';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-15769042', 'PURCHASE', 85.750, 'HOLD', 'Noon Online', NULL, NOW(3) - INTERVAL 30 MINUTE FROM card WHERE last4 = '1004';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-47320681', 'PURCHASE', 9.990, 'SUCCESSFUL', 'Netflix', NULL, NOW(3) - INTERVAL 4 DAY FROM card WHERE last4 = '1005';
INSERT INTO card_transaction (card_id, tx_reference, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'TXN-92614085', 'ATM_WITHDRAWAL', 100.000, 'SUCCESSFUL', NULL, 'ATM-BH-007', NOW(3) - INTERVAL 6 HOUR FROM card WHERE last4 = '1006';

-- The held payment for Ali's card: released automatically after the configured time
INSERT INTO held_payment (transaction_id, status, release_due_at)
SELECT id, 'HOLD', NOW() + INTERVAL 60 MINUTE FROM card_transaction WHERE tx_reference = 'TXN-15769042';