-- Replace sequential ids with random-looking 10-digit ids and keep all data and relations.
-- Existing rows (ids below 1,000,000,000) are mapped with a fixed bijection: new_id = 1000000000 + (id * 2654435761 mod 9000000000).
-- The multiplier is coprime with 9000000000, so two different old ids can never get the same new id.
-- New rows get their ids from the application (RandomIdGenerator) or from the column default below.
-- audit_log: only its reference columns (staff_id, customer_id, ...) are remapped, never its content.
-- The append-only trigger is dropped for that remap and created again straight after.

SET FOREIGN_KEY_CHECKS = 0;
DROP TRIGGER trg_audit_no_update;

-- staff_account.id and everything that points to it
UPDATE chat_session SET agent_id = 1000000000 + MOD(agent_id * 2654435761, 9000000000) WHERE agent_id < 1000000000;
UPDATE chat_message SET agent_id = 1000000000 + MOD(agent_id * 2654435761, 9000000000) WHERE agent_id < 1000000000;
UPDATE verification_check SET agent_id = 1000000000 + MOD(agent_id * 2654435761, 9000000000) WHERE agent_id < 1000000000;
UPDATE request SET created_by = 1000000000 + MOD(created_by * 2654435761, 9000000000) WHERE created_by < 1000000000;
UPDATE request SET decided_by = 1000000000 + MOD(decided_by * 2654435761, 9000000000) WHERE decided_by < 1000000000;
UPDATE request_status_history SET changed_by = 1000000000 + MOD(changed_by * 2654435761, 9000000000) WHERE changed_by < 1000000000;
UPDATE access_request SET staff_id = 1000000000 + MOD(staff_id * 2654435761, 9000000000) WHERE staff_id < 1000000000;
UPDATE access_request SET decided_by = 1000000000 + MOD(decided_by * 2654435761, 9000000000) WHERE decided_by < 1000000000;
UPDATE email_token SET staff_id = 1000000000 + MOD(staff_id * 2654435761, 9000000000) WHERE staff_id < 1000000000;
UPDATE email_token SET created_by = 1000000000 + MOD(created_by * 2654435761, 9000000000) WHERE created_by < 1000000000;
UPDATE rule_setting SET updated_by = 1000000000 + MOD(updated_by * 2654435761, 9000000000) WHERE updated_by < 1000000000;
UPDATE app_setting SET updated_by = 1000000000 + MOD(updated_by * 2654435761, 9000000000) WHERE updated_by < 1000000000;
UPDATE notification SET recipient_id = 1000000000 + MOD(recipient_id * 2654435761, 9000000000) WHERE recipient_id < 1000000000;
UPDATE audit_log SET staff_id = 1000000000 + MOD(staff_id * 2654435761, 9000000000) WHERE staff_id < 1000000000;
UPDATE staff_account SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- customer.id
UPDATE wallet SET customer_id = 1000000000 + MOD(customer_id * 2654435761, 9000000000) WHERE customer_id < 1000000000;
UPDATE card SET customer_id = 1000000000 + MOD(customer_id * 2654435761, 9000000000) WHERE customer_id < 1000000000;
UPDATE chat_session SET customer_id = 1000000000 + MOD(customer_id * 2654435761, 9000000000) WHERE customer_id < 1000000000;
UPDATE request SET customer_id = 1000000000 + MOD(customer_id * 2654435761, 9000000000) WHERE customer_id < 1000000000;
UPDATE audit_log SET customer_id = 1000000000 + MOD(customer_id * 2654435761, 9000000000) WHERE customer_id < 1000000000;
UPDATE customer SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- wallet.id
UPDATE card SET wallet_id = 1000000000 + MOD(wallet_id * 2654435761, 9000000000) WHERE wallet_id < 1000000000;
UPDATE wallet SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- card.id
UPDATE card SET replaced_by_id = 1000000000 + MOD(replaced_by_id * 2654435761, 9000000000) WHERE replaced_by_id < 1000000000;
UPDATE card_transaction SET card_id = 1000000000 + MOD(card_id * 2654435761, 9000000000) WHERE card_id < 1000000000;
UPDATE pin_attempt SET card_id = 1000000000 + MOD(card_id * 2654435761, 9000000000) WHERE card_id < 1000000000;
UPDATE request SET card_id = 1000000000 + MOD(card_id * 2654435761, 9000000000) WHERE card_id < 1000000000;
UPDATE block_event SET card_id = 1000000000 + MOD(card_id * 2654435761, 9000000000) WHERE card_id < 1000000000;
UPDATE audit_log SET card_id = 1000000000 + MOD(card_id * 2654435761, 9000000000) WHERE card_id < 1000000000;
UPDATE card SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- card_transaction.id
UPDATE card_transaction SET related_tx_id = 1000000000 + MOD(related_tx_id * 2654435761, 9000000000) WHERE related_tx_id < 1000000000;
UPDATE held_payment SET transaction_id = 1000000000 + MOD(transaction_id * 2654435761, 9000000000) WHERE transaction_id < 1000000000;
UPDATE held_payment SET refund_tx_id = 1000000000 + MOD(refund_tx_id * 2654435761, 9000000000) WHERE refund_tx_id < 1000000000;
UPDATE block_event SET trigger_tx_id = 1000000000 + MOD(trigger_tx_id * 2654435761, 9000000000) WHERE trigger_tx_id < 1000000000;
UPDATE card_transaction SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- held_payment.id
UPDATE request SET held_payment_id = 1000000000 + MOD(held_payment_id * 2654435761, 9000000000) WHERE held_payment_id < 1000000000;
UPDATE held_payment SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- chat_session.id
UPDATE chat_message SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE verification_check SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE request SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE chat_document SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE notification SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE chat_rating SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE audit_log SET chat_id = 1000000000 + MOD(chat_id * 2654435761, 9000000000) WHERE chat_id < 1000000000;
UPDATE chat_session SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- request.id
UPDATE request_status_history SET request_id = 1000000000 + MOD(request_id * 2654435761, 9000000000) WHERE request_id < 1000000000;
UPDATE chat_document SET request_id = 1000000000 + MOD(request_id * 2654435761, 9000000000) WHERE request_id < 1000000000;
UPDATE notification SET request_id = 1000000000 + MOD(request_id * 2654435761, 9000000000) WHERE request_id < 1000000000;
UPDATE audit_log SET request_id = 1000000000 + MOD(request_id * 2654435761, 9000000000) WHERE request_id < 1000000000;
UPDATE request SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- tables that nothing points to
UPDATE access_request SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;
UPDATE chat_document SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;
UPDATE notification SET id = 1000000000 + MOD(id * 2654435761, 9000000000) WHERE id < 1000000000;

-- Entity tables: no more AUTO_INCREMENT, the database default is a random 10-digit id
ALTER TABLE staff_account MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE customer MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE wallet MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE card MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE card_transaction MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE held_payment MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE chat_session MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE request MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE access_request MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE chat_document MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));
ALTER TABLE notification MODIFY id BIGINT NOT NULL DEFAULT (1000000000 + FLOOR(RAND() * 9000000000));

-- audit_log stays append-only
CREATE TRIGGER trg_audit_no_update BEFORE UPDATE ON audit_log
FOR EACH ROW SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'audit_log is append-only: updates are not allowed';

SET FOREIGN_KEY_CHECKS = 1;
