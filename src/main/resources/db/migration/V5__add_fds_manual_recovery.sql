-- Additive: do not change existing FDS states, counts or failure reasons.
ALTER TABLE account_transfer ADD COLUMN fds_manual_used BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE fds_manual_recovery (
    transfer_id BIGINT PRIMARY KEY REFERENCES account_transfer(id),
    attempt_number INTEGER NOT NULL CHECK (attempt_number > 0),
    operator_id VARCHAR(80) NOT NULL,
    reason_code VARCHAR(40) NOT NULL CHECK (reason_code IN ('REDIS_RESTORED', 'DATABASE_RESTORED')),
    outcome VARCHAR(20) NOT NULL CHECK (outcome IN ('PROCESSING', 'COMPLETED', 'FAILED')),
    failure_code VARCHAR(100),
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    finished_at TIMESTAMP WITH TIME ZONE
);
