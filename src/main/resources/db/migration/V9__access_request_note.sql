ALTER TABLE access_request
    ADD COLUMN requester_note VARCHAR(255) NULL AFTER request_type;