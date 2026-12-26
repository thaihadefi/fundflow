CREATE TABLE app_user (
    id            UUID PRIMARY KEY,
    email         VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('INVESTOR', 'COMPLIANCE', 'FUND_MANAGER')),
    created_at    TIMESTAMPTZ  NOT NULL
);

CREATE TABLE fund (
    id               UUID PRIMARY KEY,
    manager_id       UUID          NOT NULL REFERENCES app_user (id),
    name             VARCHAR(200)  NOT NULL,
    hard_cap         NUMERIC(19, 2) NOT NULL CHECK (hard_cap > 0),
    min_ticket       NUMERIC(19, 2) NOT NULL CHECK (min_ticket > 0),
    committed_amount NUMERIC(19, 2) NOT NULL DEFAULT 0,
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('DRAFT', 'OPEN', 'CLOSED')),
    created_at       TIMESTAMPTZ   NOT NULL,
    CONSTRAINT fund_min_ticket_within_cap CHECK (min_ticket <= hard_cap),
    -- Last line of defence: holds even if application code has a bug.
    CONSTRAINT fund_committed_within_cap CHECK (committed_amount >= 0 AND committed_amount <= hard_cap)
);
CREATE INDEX fund_manager_idx ON fund (manager_id);
