-- Customer photos in a chat (proposal FR11 and FR16): images only, so the type is plain text (the first design also
-- allowed PDF as an enum value). The file itself is stored encrypted outside the database; this table keeps its details.
ALTER TABLE chat_document MODIFY mime_type VARCHAR(30) NOT NULL;
