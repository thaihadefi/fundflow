-- The page the e-mail's button opens, for example /profile. NULL means no button.
ALTER TABLE outbox_message ADD COLUMN path VARCHAR(200);
