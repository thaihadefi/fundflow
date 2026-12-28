CREATE TABLE login_attempts (
    address VARCHAR(45) NOT NULL,
    email VARCHAR(254) NOT NULL,
    attempts INTEGER NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (address, email)
);

CREATE INDEX login_attempts_expiry ON login_attempts (expires_at);
