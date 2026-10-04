-- Preserve every existing PENDING/SENT/FAILED value and Alert evidence.
-- Existing SENT rows keep a null sent_at: no historical receipt is invented.
ALTER TABLE fraud_alert
    ADD COLUMN notification_attempt_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN notification_started_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN notification_lease_until TIMESTAMP WITH TIME ZONE,
    ADD COLUMN notification_next_retry_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN notification_failure_code VARCHAR(40),
    ADD COLUMN notification_sent_at TIMESTAMP WITH TIME ZONE,
    ADD COLUMN notification_manual_used BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE fraud_alert DROP CONSTRAINT ck_fraud_alert_notification_status;
ALTER TABLE fraud_alert
    ADD CONSTRAINT ck_fraud_alert_notification_status
        CHECK (notification_status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED')),
    ADD CONSTRAINT ck_notification_attempts CHECK (notification_attempt_count >= 0),
    ADD CONSTRAINT ck_notification_lease CHECK (
        (notification_started_at IS NULL AND notification_lease_until IS NULL)
        OR (notification_started_at IS NOT NULL AND notification_lease_until IS NOT NULL
            AND notification_lease_until > notification_started_at)),
    ADD CONSTRAINT ck_notification_processing CHECK (
        notification_status <> 'PROCESSING' OR
        (notification_attempt_count > 0 AND notification_started_at IS NOT NULL
         AND notification_lease_until IS NOT NULL AND notification_failure_code IS NULL)),
    ADD CONSTRAINT ck_notification_failure CHECK (notification_failure_code IS NULL OR
        (notification_status = 'FAILED' AND notification_failure_code IN
         ('RATE_LIMITED', 'TRANSPORT_UNAVAILABLE', 'REMOTE_SERVER_ERROR', 'OUTCOME_UNKNOWN',
          'INVALID_REQUEST', 'DESTINATION_REJECTED', 'INVALID_RETRY_AFTER', 'UNEXPECTED_RESPONSE'))),
    ADD CONSTRAINT ck_notification_retry CHECK (notification_next_retry_at IS NULL OR
        (notification_status = 'FAILED' AND notification_attempt_count > 0
         AND notification_started_at IS NOT NULL AND notification_failure_code IS NOT NULL
         AND notification_next_retry_at > notification_started_at AND NOT notification_manual_used
         AND notification_failure_code IN
         ('RATE_LIMITED', 'TRANSPORT_UNAVAILABLE', 'REMOTE_SERVER_ERROR', 'OUTCOME_UNKNOWN'))),
    ADD CONSTRAINT ck_notification_sent CHECK (notification_sent_at IS NULL OR
        (notification_status = 'SENT' AND notification_started_at IS NOT NULL
         AND notification_sent_at >= notification_started_at)),
    ADD CONSTRAINT ck_notification_manual CHECK (NOT notification_manual_used OR notification_attempt_count > 0);

CREATE INDEX idx_notification_candidates
    ON fraud_alert (notification_status, notification_next_retry_at, id);

CREATE TABLE notification_destination (
    destination_key VARCHAR(20) PRIMARY KEY CHECK (destination_key = 'SLACK'),
    stopped BOOLEAN NOT NULL DEFAULT FALSE,
    stop_reason VARCHAR(40),
    next_allowed_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_notification_destination_stop CHECK (
        (NOT stopped AND stop_reason IS NULL) OR
        (stopped AND stop_reason IS NOT NULL AND stop_reason IN
         ('RATE_LIMITED', 'TRANSPORT_UNAVAILABLE', 'REMOTE_SERVER_ERROR', 'OUTCOME_UNKNOWN',
          'INVALID_REQUEST', 'DESTINATION_REJECTED', 'INVALID_RETRY_AFTER', 'UNEXPECTED_RESPONSE')))
);
INSERT INTO notification_destination (destination_key) VALUES ('SLACK');
