-- Card number is shown only in PCI DSS masked form (first 6 and last 4 digits)
ALTER TABLE card
    ADD COLUMN first6 CHAR(6) NOT NULL AFTER wallet_id;
