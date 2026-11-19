-- Three more test customers for the evaluation sessions, so each tester can use a fresh active card (fake data for development only).
-- Since V30 the ids are UUID v7 values without a column default, so every row gets its id here, built like in V30
-- (a time part and a random part). References (customer, wallet, card) come from the column defaults.
INSERT INTO customer (id, cpr, full_name, date_of_birth, address, email, mobile) VALUES
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000011', 'Khalil Ibrahim Jaffar',  '1990-04-12', 'Building 22, Road 1816, Isa Town',  'khalil.i@example.com', '33100011'),
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000012', 'Ahmed Salman Marhoon',   '1985-09-03', 'Building 41, Road 3309, Sitra',     'ahmed.s@example.com',  '33100012'),
(UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
 '990000013', 'Amin Hussain Radhi',     '1996-01-25', 'Building 7, Road 2514, Budaiya',    'amin.h@example.com',   '33100013');

-- Wallets: Ahmed has a low balance (to see a declined payment), Amin a high one.
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 800.000 FROM customer WHERE cpr = '990000011';
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 150.000 FROM customer WHERE cpr = '990000012';
INSERT INTO wallet (id, customer_id, balance)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 3000.000 FROM customer WHERE cpr = '990000013';

INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       w.customer_id, w.id, '400000', '2210', 'PHYSICAL', '2029-08-31'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000011';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       w.customer_id, w.id, '400000', '7733', 'PHYSICAL', '2028-12-31'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000012';
INSERT INTO card (id, customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       w.customer_id, w.id, '400000', '4519', 'PHYSICAL', '2030-03-31'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000013';

-- A little history for each card
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 'PURCHASE', 14.750, 'SUCCESSFUL', 'Talabat', NULL, NOW(3) - INTERVAL 2 DAY FROM card WHERE last4 = '2210';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 'PURCHASE', 22.000, 'SUCCESSFUL', 'Carrefour', NULL, NOW(3) - INTERVAL 3 DAY FROM card WHERE last4 = '7733';
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       id, 'ATM_WITHDRAWAL', 60.000, 'SUCCESSFUL', NULL, 'ATM-BH-009', NOW(3) - INTERVAL 1 DAY FROM card WHERE last4 = '4519';

-- Opening deposit, calculated like V23, so every wallet balance matches its transactions
INSERT INTO card_transaction (id, card_id, tx_type, amount, status, merchant, occurred_at)
SELECT UNHEX(CONCAT(LPAD(HEX(CAST(FLOOR(UNIX_TIMESTAMP(NOW(3)) * 1000) AS UNSIGNED)), 12, '0'), '7', SUBSTRING(HEX(RANDOM_BYTES(2)), 2, 3), LPAD(HEX(128 | (ASCII(RANDOM_BYTES(1)) & 63)), 2, '0'), HEX(RANDOM_BYTES(7)))),
       c.id,
       'TOP_UP',
       w.balance + COALESCE(SUM(CASE WHEN t.status IN ('SUCCESSFUL', 'HOLD')
                                      AND t.tx_type IN ('PURCHASE', 'ATM_WITHDRAWAL', 'FEE')
                                     THEN t.amount END), 0),
       'SUCCESSFUL',
       'Opening deposit',
       NOW(3) - INTERVAL 30 DAY
FROM card c
    JOIN wallet w ON w.id = c.wallet_id
    LEFT JOIN card_transaction t ON t.card_id = c.id
WHERE c.last4 IN ('2210', '7733', '4519')
GROUP BY c.id, w.balance;
