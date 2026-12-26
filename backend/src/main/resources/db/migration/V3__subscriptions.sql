CREATE TABLE subscription (
    id               UUID PRIMARY KEY,
    fund_id          UUID           NOT NULL REFERENCES fund (id),
    investor_id      UUID           NOT NULL REFERENCES investor (id),
    requested_amount NUMERIC(19, 2) NOT NULL CHECK (requested_amount > 0),
    accepted_amount  NUMERIC(19, 2),
    status           VARCHAR(30)    NOT NULL CHECK (status IN
        ('SUBMITTED', 'COMPLIANCE_APPROVED', 'ACCEPTED', 'REJECTED', 'CANCELLED', 'VOIDED')),
    reason           VARCHAR(500),
    idempotency_key  VARCHAR(100)   NOT NULL,
    created_at       TIMESTAMPTZ    NOT NULL,
    updated_at       TIMESTAMPTZ    NOT NULL,
    -- A retried request can never create a second subscription.
    CONSTRAINT subscription_idempotency_key UNIQUE (investor_id, idempotency_key),
    CONSTRAINT subscription_accepted_within_requested
        CHECK (accepted_amount > 0 AND accepted_amount <= requested_amount),
    CONSTRAINT subscription_accepted_has_amount
        CHECK ((status IN ('ACCEPTED', 'VOIDED')) = (accepted_amount IS NOT NULL))
);
CREATE INDEX subscription_fund_idx ON subscription (fund_id);
CREATE INDEX subscription_status_idx ON subscription (status);
