CREATE TABLE investor (
    id                  UUID PRIMARY KEY,
    user_id             UUID         NOT NULL UNIQUE REFERENCES app_user (id),
    legal_name          VARCHAR(200) NOT NULL,
    country             VARCHAR(2)   NOT NULL,
    investor_type       VARCHAR(20)  NOT NULL CHECK (investor_type IN ('INDIVIDUAL', 'INSTITUTION')),
    -- Answers that depend on the investor type; the allowed keys come from KycPolicy.
    details             JSONB        NOT NULL,
    kyc_status          VARCHAR(20)  NOT NULL CHECK (kyc_status IN ('PENDING', 'CHANGES_REQUESTED', 'APPROVED', 'REJECTED')),
    confirmed_checklist JSONB        NOT NULL,
    reject_reason       VARCHAR(500),
    version             BIGINT       NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL
);
CREATE INDEX investor_kyc_status_idx ON investor (kyc_status);

CREATE TABLE review_comment (
    id          UUID PRIMARY KEY,
    investor_id UUID         NOT NULL REFERENCES investor (id),
    field_key   VARCHAR(50)  NOT NULL,
    message     VARCHAR(500) NOT NULL,
    author_id   UUID         NOT NULL REFERENCES app_user (id),
    created_at  TIMESTAMPTZ  NOT NULL,
    resolved_at TIMESTAMPTZ
);
CREATE INDEX review_comment_investor_idx ON review_comment (investor_id);
