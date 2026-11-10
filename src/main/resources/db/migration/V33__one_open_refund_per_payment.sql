-- A refund is asked per held payment, not per card: two stuck payments on one card can each have an open request.
-- Other request types stay one open request per card and type.
-- open_target is the held payment for a refund and the card for every other request.
ALTER TABLE `request`
    ADD COLUMN open_target BINARY(16) GENERATED ALWAYS AS (COALESCE(held_payment_id, card_id)) STORED;

-- Keeps an index on card_id for its foreign key once the old unique key is gone.
CREATE INDEX ix_request_card ON `request` (card_id);

ALTER TABLE `request` DROP INDEX uq_one_open_request;
ALTER TABLE `request` ADD CONSTRAINT uq_one_open_request UNIQUE (open_target, request_type, open_flag);
