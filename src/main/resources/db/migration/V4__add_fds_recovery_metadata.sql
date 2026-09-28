-- Additive only: preserve all existing states, attempt counts and failure reasons.
-- Legacy rows retain null metadata; a null lease must never mean expired/retryable.
ALTER TABLE account_transfer
    ADD COLUMN fds_started_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN fds_lease_until TIMESTAMP WITH TIME ZONE,
    ADD COLUMN fds_next_retry_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE account_transfer
    ADD CONSTRAINT ck_account_transfer_fds_lease_pair CHECK (
        (fds_started_at IS NULL AND fds_lease_until IS NULL)
        OR (fds_started_at IS NOT NULL AND fds_lease_until IS NOT NULL
            AND fds_lease_until > fds_started_at)
    ),
    ADD CONSTRAINT ck_account_transfer_fds_retry_metadata CHECK (
        fds_next_retry_at IS NULL
        OR (fds_status = 'FAILED' AND fds_started_at IS NOT NULL
            AND fds_next_retry_at > fds_started_at)
    );
