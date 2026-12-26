CREATE TABLE activity (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subject_type VARCHAR(20) NOT NULL,
    subject_id   UUID        NOT NULL,
    action       VARCHAR(40) NOT NULL,
    note         VARCHAR(500),
    actor_id     UUID        NOT NULL REFERENCES app_user (id),
    created_at   TIMESTAMPTZ NOT NULL
);
CREATE INDEX activity_subject_idx ON activity (subject_type, subject_id, id);

CREATE TABLE outbox_message (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    recipient_id    UUID         NOT NULL REFERENCES app_user (id),
    subject         VARCHAR(200) NOT NULL,
    body            TEXT         NOT NULL,
    status          VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts        INT          NOT NULL,
    next_attempt_at TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    sent_at         TIMESTAMPTZ
);
CREATE INDEX outbox_pending_idx ON outbox_message (id) WHERE status = 'PENDING';
