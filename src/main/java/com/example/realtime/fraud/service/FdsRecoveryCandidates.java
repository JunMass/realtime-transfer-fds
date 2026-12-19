package com.example.realtime.fraud.service;

import com.example.realtime.transfer.domain.FdsFailure;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

/** A bounded observation, not a claim. Recovery rechecks under the transfer row lock. */
public class FdsRecoveryCandidates {
    /**
     * Served by the partial index idx_account_transfer_fds_unfinished (V8). Each OR arm here must keep
     * implying an arm of that index's WHERE clause, or PostgreSQL falls back to reading finished rows.
     */
    static final String SQL = """
            SELECT id FROM account_transfer
            WHERE status = 'COMPLETED' AND completed_at IS NOT NULL
              AND (
                (fds_status = 'PENDING'
                  AND completed_at <= statement_timestamp() - (? * interval '1 millisecond'))
                OR (fds_status = 'FAILED' AND fds_failure_reason IN (?, ?)
                  AND fds_next_retry_at IS NOT NULL AND fds_next_retry_at <= statement_timestamp())
                OR (fds_status = 'PROCESSING' AND fds_started_at IS NOT NULL
                  AND fds_lease_until IS NOT NULL AND fds_lease_until <= statement_timestamp())
              )
            ORDER BY completed_at, id
            LIMIT ?
            """;
    private final JdbcTemplate jdbc;
    private final FdsRecoveryProperties policy;

    public FdsRecoveryCandidates(JdbcTemplate jdbc, FdsRecoveryProperties policy) {
        this.jdbc = jdbc;
        this.policy = policy;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 10)
    public List<Long> find() {
        if (!policy.enabled()) return List.of();
        // Do not exclude old/exhausted rows: the claim path must close them, not leave them stuck.
        return jdbc.queryForList(SQL, Long.class, policy.pendingGrace().toMillis(),
                FdsFailure.FDS_REDIS_UNAVAILABLE.name(), FdsFailure.FDS_DB_TRANSIENT.name(), policy.batchSize());
    }
}
