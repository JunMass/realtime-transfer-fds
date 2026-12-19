-- Index the FDS lookups by the columns they filter and sort on.
--
-- History check (FdsHistoryVerifier): source_account_id = ? and a completed_at range.
-- The old index on source_account_id alone made it read every transfer of the account
-- and filter by time, so a busy account cost one heap page per old transfer.
CREATE INDEX idx_account_transfer_source_completed_at
    ON account_transfer (source_account_id, completed_at);
-- The new index starts with the same column, so lookups by source account alone still use it.
DROP INDEX idx_account_transfer_source_account;

-- Recovery scan (FdsRecoveryCandidates) and the PENDING backlog in /actuator/info.
-- Only rows with FDS work left are indexed: PENDING, PROCESSING and FAILED with a retry time.
-- Finished rows (COMPLETED, or FAILED with no retry) never enter it, so it stays small as history grows.
-- Each OR arm matches an arm of the recovery query, which lets PostgreSQL prove the query fits.
CREATE INDEX idx_account_transfer_fds_unfinished
    ON account_transfer (completed_at, id)
    WHERE status = 'COMPLETED'
      AND (fds_status = 'PENDING'
        OR fds_status = 'PROCESSING'
        OR (fds_status = 'FAILED' AND fds_next_retry_at IS NOT NULL));
-- Replaced: it also held fds_attempt_count, which no query filters on.
DROP INDEX idx_account_transfer_fds_recovery;
