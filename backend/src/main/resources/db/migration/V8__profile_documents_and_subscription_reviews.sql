ALTER TABLE investor
    DROP CONSTRAINT investor_kyc_status_check,
    ALTER COLUMN legal_name DROP NOT NULL,
    ALTER COLUMN country DROP NOT NULL,
    ADD COLUMN reminded_at TIMESTAMPTZ,
    ADD CHECK (kyc_status IN ('DRAFT','PENDING','CHANGES_REQUESTED','APPROVED','REJECTED')),
    ADD CHECK (kyc_status = 'DRAFT' OR
        (legal_name IS NOT NULL AND trim(legal_name) <> '' AND country IS NOT NULL AND trim(country) <> ''));

CREATE TABLE investor_document (
    investor_id UUID REFERENCES investor(id),
    type VARCHAR(50),
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(30) NOT NULL,
    content BYTEA NOT NULL CHECK (octet_length(content) BETWEEN 1 AND 5242880),
    uploaded_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (investor_id, type)
);

ALTER TABLE subscription
    DROP CONSTRAINT subscription_status_check,
    ADD CHECK (status IN ('SUBMITTED','COMPLIANCE_APPROVED','CHANGES_REQUESTED','ACCEPTED','REJECTED','CANCELLED','VOIDED')),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN reminded_at TIMESTAMPTZ,
    -- NULL until the first edit, so existing offers and demo inserts need no backfill.
    ADD COLUMN original_amount NUMERIC(19,2);
