-- A held payment is money taken from the wallet that did not reach the merchant.
-- The processor either returns it by itself (RELEASED) or it stays stuck (NEEDS_REVIEW) until Cards refunds it (REFUNDED).
-- The new values are added at the end of each list, so the existing rows keep their meaning.
ALTER TABLE held_payment
    MODIFY status ENUM('HOLD','RELEASED','REFUNDED','NEEDS_REVIEW') NOT NULL DEFAULT 'HOLD',
    ADD COLUMN processor_outcome ENUM('RETURNS','NOT_RETURNED') NOT NULL DEFAULT 'RETURNS' AFTER status;

-- The payment shows the same three states in the customer statement.
ALTER TABLE card_transaction
    MODIFY status ENUM('HOLD','SUCCESSFUL','DECLINED','REFUNDED','RELEASED','NEEDS_REVIEW') NOT NULL;
