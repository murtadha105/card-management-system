-- Why a card is replaced. Decides the fee: lost and damaged cards pay it, stolen and fraud cards do not.
ALTER TABLE request
    ADD COLUMN reason_category ENUM('LOST','STOLEN','DAMAGED','FRAUD') NULL AFTER reason;
