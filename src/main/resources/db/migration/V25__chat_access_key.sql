-- The secret key of a chat. The customer's browser receives the key in a cookie when the chat starts; only its
-- SHA-256 fingerprint is stored here. A chat without a fingerprint (started before this version) cannot be
-- opened by a customer any more, which is fine because those chats are finished.
ALTER TABLE chat_session
    ADD COLUMN access_key_hash CHAR(64) NULL AFTER chat_number;
