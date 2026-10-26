-- Test wallets (one per test customer, fake balances)
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0001', 850.500 FROM customer WHERE cpr = '990000001';
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0002', 1200.000 FROM customer WHERE cpr = '990000002';
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0003', 45.250 FROM customer WHERE cpr = '990000003';
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0004', 3000.000 FROM customer WHERE cpr = '990000004';
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0005', 500.000 FROM customer WHERE cpr = '990000005';
INSERT INTO wallet (customer_id, wallet_ref, balance)
SELECT id, 'WLT-0006', 150.750 FROM customer WHERE cpr = '990000006';