-- More test customers for the held payment and ATM demos (fake data for development only).
-- Card numbers are 16 digits with a valid Luhn check digit; only the first 6 and last 4 are stored.
-- References (customer, wallet, card, transaction) and ids come from the column defaults.
INSERT INTO customer (cpr, full_name, date_of_birth, address, email, mobile) VALUES
('990000007', 'Sara Ahmed Hasan',      '1993-03-18', 'Building 15, Road 2208, Manama',     'sara.ahmed@example.com', '33100007'),
('990000008', 'Yousif Khalid Mansoor', '1987-11-02', 'Building 30, Road 1507, Muharraq',   'yousif.k@example.com',   '33100008'),
('990000009', 'Hessa Mohamed Ali',     '1998-06-27', 'Building 8, Road 3612, Riffa',       'hessa.m@example.com',    '33100009'),
('990000010', 'Omar Fawzi Nasser',     '1982-12-09', 'Building 52, Road 4120, Hamad Town', 'omar.f@example.com',     '33100010');

-- Wallets: Yousif has a low balance (to see a declined payment), Omar a high one (to test large withdrawals).
INSERT INTO wallet (customer_id, balance) SELECT id, 2500.000 FROM customer WHERE cpr = '990000007';
INSERT INTO wallet (customer_id, balance) SELECT id,  120.500 FROM customer WHERE cpr = '990000008';
INSERT INTO wallet (customer_id, balance) SELECT id,  950.000 FROM customer WHERE cpr = '990000009';
INSERT INTO wallet (customer_id, balance) SELECT id, 5000.000 FROM customer WHERE cpr = '990000010';

INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '6786', 'PHYSICAL', '2029-10-31'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000007';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '9360', 'PHYSICAL', '2028-09-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000008';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '3575', 'VIRTUAL', '2027-11-30'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000009';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '4867', 'PHYSICAL', '2030-02-28'
FROM wallet w JOIN customer c ON c.id = w.customer_id WHERE c.cpr = '990000010';

-- A little history for each card
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'PURCHASE', 18.500, 'SUCCESSFUL', 'Talabat', NULL, NOW(3) - INTERVAL 3 DAY FROM card WHERE last4 = '6786';
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'ATM_WITHDRAWAL', 50.000, 'SUCCESSFUL', NULL, 'ATM-BH-014', NOW(3) - INTERVAL 1 DAY FROM card WHERE last4 = '6786';
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'PURCHASE', 9.250, 'SUCCESSFUL', 'Carrefour', NULL, NOW(3) - INTERVAL 2 DAY FROM card WHERE last4 = '9360';
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'PURCHASE', 32.000, 'SUCCESSFUL', 'Amazon', NULL, NOW(3) - INTERVAL 5 DAY FROM card WHERE last4 = '3575';
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, terminal_id, occurred_at)
SELECT id, 'ATM_WITHDRAWAL', 100.000, 'SUCCESSFUL', NULL, 'ATM-BH-003', NOW(3) - INTERVAL 4 DAY FROM card WHERE last4 = '4867';

-- Opening deposit, calculated like V18, so every wallet balance matches its transactions
INSERT INTO card_transaction (card_id, tx_type, amount, status, merchant, occurred_at)
SELECT c.id,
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
WHERE c.last4 IN ('6786', '9360', '3575', '4867')
GROUP BY c.id, w.balance;
