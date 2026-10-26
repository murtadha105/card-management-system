-- Public customer reference: random-looking, used in URLs instead of the internal id
ALTER TABLE customer ADD COLUMN customer_ref CHAR(12) NULL AFTER id;

UPDATE customer SET customer_ref = '730184926051' WHERE cpr = '990000001';
UPDATE customer SET customer_ref = '294857103668' WHERE cpr = '990000002';
UPDATE customer SET customer_ref = '581920374495' WHERE cpr = '990000003';
UPDATE customer SET customer_ref = '846205917320' WHERE cpr = '990000004';
UPDATE customer SET customer_ref = '167493850287' WHERE cpr = '990000005';
UPDATE customer SET customer_ref = '352761948104' WHERE cpr = '990000006';

ALTER TABLE customer
    MODIFY customer_ref CHAR(12) NOT NULL,
    ADD CONSTRAINT uq_customer_ref UNIQUE (customer_ref);