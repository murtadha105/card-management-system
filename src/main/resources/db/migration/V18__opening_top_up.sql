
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
GROUP BY c.id, w.balance;

