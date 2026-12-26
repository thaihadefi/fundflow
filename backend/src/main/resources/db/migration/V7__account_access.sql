ALTER TABLE app_user ADD COLUMN google_subject VARCHAR(255) UNIQUE,
    ALTER COLUMN password_hash DROP NOT NULL;

CREATE TABLE password_reset (
    user_id UUID PRIMARY KEY REFERENCES app_user(id),
    code_hash VARCHAR(100),
    sent_at TIMESTAMPTZ NOT NULL,
    failures BIGINT[] NOT NULL DEFAULT '{}'
);
