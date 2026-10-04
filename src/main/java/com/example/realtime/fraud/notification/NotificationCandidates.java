package com.example.realtime.fraud.notification;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import java.util.List;

public class NotificationCandidates {
    private final JdbcTemplate jdbc;
    private final NotificationProperties policy;
    public NotificationCandidates(JdbcTemplate jdbc, NotificationProperties policy) {
        this.jdbc = jdbc;
        this.policy = policy;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 10)
    public List<Long> find() {
        if (!policy.enabled()) return List.of();
        return jdbc.queryForList("""
                SELECT id FROM fraud_alert
                WHERE NOT notification_manual_used AND notification_attempt_count < ?
                  AND (notification_status = 'PENDING'
                    OR (notification_status = 'FAILED' AND notification_next_retry_at <= statement_timestamp()
                        AND notification_failure_code IN
                            ('RATE_LIMITED','TRANSPORT_UNAVAILABLE','REMOTE_SERVER_ERROR','OUTCOME_UNKNOWN')))
                ORDER BY created_at, id LIMIT ?
                """, Long.class, policy.maxAttempts(), policy.batchSize());
    }
}
