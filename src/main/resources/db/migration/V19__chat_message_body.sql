-- Chat messages are limited to 1000 characters, so a VARCHAR column is enough and maps cleanly to the entity.
ALTER TABLE chat_message MODIFY body VARCHAR(1000) NOT NULL;
