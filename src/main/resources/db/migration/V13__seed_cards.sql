-- Test cards (fake numbers: only first 6 and last 4 digits are stored). All start ACTIVE.
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1001', 'PHYSICAL', '2029-08-31' FROM wallet w WHERE w.wallet_ref = 'WLT-0001';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1002', 'PHYSICAL', '2028-11-30' FROM wallet w WHERE w.wallet_ref = 'WLT-0002';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1003', 'PHYSICAL', '2029-03-31' FROM wallet w WHERE w.wallet_ref = 'WLT-0003';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1004', 'PHYSICAL', '2030-01-31' FROM wallet w WHERE w.wallet_ref = 'WLT-0004';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1005', 'VIRTUAL', '2027-12-31' FROM wallet w WHERE w.wallet_ref = 'WLT-0005';
INSERT INTO card (customer_id, wallet_id, first6, last4, card_type, expiry_date)
SELECT w.customer_id, w.id, '400000', '1006', 'PHYSICAL', '2029-06-30' FROM wallet w WHERE w.wallet_ref = 'WLT-0006';