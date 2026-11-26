-- Seed data to check the request flow end to end (fake data, development only).
-- NOT a Flyway migration: run it by hand once on your local card_mgmt database. Does not touch CRD-3801253497 or REQ-66TT62E95DA7Y1NX.
-- Customers 990000021..026, one card each, mobile 33100021..026. Every wallet reconciles through an opening TOP_UP.
-- Run this script ONCE: a second run fails on the unique CPR. It runs in one transaction, so a failure leaves nothing half-inserted.
START TRANSACTION;

-- 990000021 / card ****3101 / ACTIVE / expiry 2029-06-30: Baseline: active card. Use it to check the chat, PIN lock after wrong PINs, and the fee.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000021', 'Hassan Ali Mirza', '1991-02-14', 'Flow check, Manama', 'hassan.m@example.com', '33100021');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 600.000 FROM customer WHERE cpr = '990000021';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3101', 'PHYSICAL', '2029-06-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000021';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 600.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000021') AND last4 = '3101';

-- 990000022 / card ****3102 / BLOCKED_PIN / expiry 2029-06-30: UNBLOCK request. Cards team sees only Unblock.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000022', 'Maryam Yusuf Sabt', '1988-11-02', 'Flow check, Manama', 'maryam.s@example.com', '33100022');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 400.000 FROM customer WHERE cpr = '990000022';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3102', 'PHYSICAL', '2029-06-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000022';
UPDATE card SET status = 'BLOCKED_PIN' WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000022') AND last4 = '3102';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 400.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000022') AND last4 = '3102';

-- 990000023 / card ****3103 / BLOCKED_PIN / expiry 2029-06-30: CLOSE_REPLACE request (lost). Balance 2.000 is below the fee, so the request goes to waiting for balance.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000023', 'Jasim Khalid Noor', '1994-07-19', 'Flow check, Manama', 'jasim.n@example.com', '33100023');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 2.000 FROM customer WHERE cpr = '990000023';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3103', 'PHYSICAL', '2029-06-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000023';
UPDATE card SET status = 'BLOCKED_PIN' WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000023') AND last4 = '3103';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 2.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000023') AND last4 = '3103';

-- 990000024 / card ****3104 / BLOCKED_PIN / expiry 2025-10-31: Expired card + UNBLOCK request. Cards team can only continue as Close and replace.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000024', 'Zainab Hamad Isa', '1987-05-30', 'Flow check, Manama', 'zainab.h@example.com', '33100024');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 350.000 FROM customer WHERE cpr = '990000024';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3104', 'PHYSICAL', '2025-10-31'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000024';
UPDATE card SET status = 'BLOCKED_PIN' WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000024') AND last4 = '3104';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 350.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000024') AND last4 = '3104';

-- 990000025 / card ****3105 / BLOCKED_FRAUD / expiry 2029-06-30: Fraud-blocked card. Request is routed to the Fraud team, not Cards.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000025', 'Omar Faisal Baker', '1993-12-08', 'Flow check, Manama', 'omar.b@example.com', '33100025');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 900.000 FROM customer WHERE cpr = '990000025';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3105', 'PHYSICAL', '2029-06-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000025';
UPDATE card SET status = 'BLOCKED_FRAUD' WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000025') AND last4 = '3105';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 900.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000025') AND last4 = '3105';

-- 990000026 / card ****3106 / FROZEN / expiry 2029-06-30: Frozen card. Unblock request goes to the Cards team.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000026', 'Latifa Saeed Ahmed', '1999-03-21', 'Flow check, Manama', 'latifa.a@example.com', '33100026');
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 500.000 FROM customer WHERE cpr = '990000026';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), w.customer_id, w.id, '400000', '3106', 'PHYSICAL', '2029-06-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000026';
UPDATE card SET status = 'FROZEN' WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000026') AND last4 = '3106';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))), id, 'TOP_UP', 500.000, 'SUCCESSFUL', 'Opening deposit', NOW(3) - INTERVAL 20 DAY FROM card WHERE customer_id = (SELECT id FROM customer WHERE cpr = '990000026') AND last4 = '3106';
COMMIT;
