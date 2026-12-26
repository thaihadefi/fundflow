CREATE TABLE ledger_entry (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fund_id         UUID           NOT NULL REFERENCES fund (id),
    subscription_id UUID           NOT NULL REFERENCES subscription (id),
    type            VARCHAR(20)    NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL,
    committed_after NUMERIC(19, 2) NOT NULL,
    actor_id        UUID           NOT NULL REFERENCES app_user (id),
    created_at      TIMESTAMPTZ    NOT NULL,
    -- One commitment and at most one reversal per subscription.
    CONSTRAINT ledger_once_per_type UNIQUE (subscription_id, type),
    CONSTRAINT ledger_sign_matches_type CHECK (
        (type = 'COMMITMENT' AND amount > 0) OR (type = 'REVERSAL' AND amount < 0))
);
CREATE INDEX ledger_fund_idx ON ledger_entry (fund_id);

-- Append-only: a mistake is corrected by a new entry, never by changing history.
CREATE FUNCTION refuse_ledger_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entry is append-only';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER ledger_append_only
    BEFORE UPDATE OR DELETE ON ledger_entry
    FOR EACH ROW EXECUTE FUNCTION refuse_ledger_change();
