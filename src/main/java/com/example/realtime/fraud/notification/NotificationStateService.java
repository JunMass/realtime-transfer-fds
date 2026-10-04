package com.example.realtime.fraud.notification;

import com.example.realtime.fraud.domain.NotificationDestination;
import com.example.realtime.fraud.domain.NotificationStatus;
import com.example.realtime.fraud.repository.FraudAlertRepository;
import com.example.realtime.fraud.repository.NotificationDestinationRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import static com.example.realtime.fraud.domain.NotificationFailure.*;

/** Always lock destination before alert. HTTP must never run inside these transactions. */
@Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
public class NotificationStateService {
    public record Attempt(long alertId, int number, String message) {
        @Override public String toString() { return "NotificationAttempt[alertId=" + alertId + ", number=" + number + "]"; }
    }
    private final FraudAlertRepository alerts;
    private final NotificationDestinationRepository destinations;
    private final JdbcTemplate jdbc;
    private final NotificationProperties policy;
    private final SlackMessageFormatter formatter;

    public NotificationStateService(FraudAlertRepository alerts, NotificationDestinationRepository destinations,
                                    JdbcTemplate jdbc, NotificationProperties policy, SlackMessageFormatter formatter) {
        this.alerts = alerts;
        this.destinations = destinations;
        this.jdbc = jdbc;
        this.policy = policy;
        this.formatter = formatter;
    }

    public Optional<Attempt> begin(long alertId) {
        if (!policy.enabled()) return Optional.empty();
        var destination = lockDestination();
        if (!destination.canSend(now())) return Optional.empty();
        // An unrecorded previous delivery may have received a long Retry-After.
        // Recovery closes expired attempts but stops the destination for operator review.
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM fraud_alert WHERE notification_status = 'PROCESSING')", Boolean.class))) {
            return Optional.empty();
        }
        var candidate = alerts.findForNotificationClaim(alertId);
        if (candidate.isEmpty()) return Optional.empty();
        var alert = candidate.get();
        Instant now = now();
        if (!alert.claimNotification(now, policy.leaseDuration(), policy.maxAttempts())) return Optional.empty();
        final String message;
        try {
            message = formatter.format(alert);
        } catch (IllegalArgumentException invalid) {
            alert.failNotification(alert.getNotificationAttemptCount(), now, INVALID_REQUEST, null, policy.maxAttempts());
            return Optional.empty();
        }
        destination.deferUntil(now.plus(policy.minimumSendInterval()));
        return Optional.of(new Attempt(alert.getId(), alert.getNotificationAttemptCount(), message));
    }

    public boolean finish(Attempt attempt, SlackDeliveryResult result) {
        Objects.requireNonNull(attempt, "attempt");
        Objects.requireNonNull(result, "result");
        var destination = lockDestination();
        var alert = alerts.findForNotificationResult(attempt.alertId())
                .orElseThrow(() -> new IllegalStateException("Notification alert missing"));
        Instant now = now();
        Instant cooldown = null;
        if (result.retryAfter() != null) {
            try {
                cooldown = now.plus(result.retryAfter());
                if (cooldown.isAfter(Instant.parse("9999-12-31T23:59:59Z"))) throw new IllegalArgumentException();
            } catch (RuntimeException invalid) {
                result = SlackDeliveryResult.failed(INVALID_RETRY_AFTER, true);
            }
        }
        // These restrictions concern the destination, even if this alert's lease expired meanwhile.
        destination.deferUntil(now.plus(policy.minimumSendInterval()));
        if (result.stopDestination()) destination.stop(result.failure());
        if (cooldown != null && result.retryAfter() != null) destination.deferUntil(cooldown);
        if (!alert.ownsNotificationAttempt(attempt.number(), now)) return false;
        if (result.delivered()) {
            alert.markNotificationSent(attempt.number(), now);
        } else {
            Instant retryAt = result.failure().retryable() && !alert.isNotificationManualUsed()
                    ? policy.nextRetryAt(attempt.number(), now).orElse(null) : null;
            if (retryAt != null && cooldown != null && cooldown.isAfter(retryAt)) retryAt = cooldown;
            alert.failNotification(attempt.number(), now, result.failure(), retryAt, policy.maxAttempts());
        }
        if (alert.isNotificationManualUsed()) {
            audit("NOTIFICATION_MANUAL_FINISHED", alert.getNotificationStatus().name(),
                    "alertId=" + alert.getId() + ";attempt=" + attempt.number()
                            + ";failure=" + alert.getNotificationFailure());
        }
        return true;
    }

    /** Close expired work, but never guess an unrecorded destination Retry-After. */
    public int recoverExpired() {
        if (!policy.enabled()) return 0;
        var destination = lockDestination();
        var ids = jdbc.queryForList("""
                SELECT id FROM fraud_alert WHERE notification_status = 'PROCESSING'
                  AND notification_lease_until <= clock_timestamp()
                ORDER BY notification_lease_until, id LIMIT ?
                """, Long.class, policy.batchSize());
        int recovered = 0;
        for (long id : ids) {
            var alert = alerts.findForNotificationResult(id).orElseThrow();
            Instant now = now();
            Instant retryAt = alert.isNotificationManualUsed() ? null
                    : policy.nextRetryAt(alert.getNotificationAttemptCount(), now).orElse(null);
            if (alert.expireNotification(now, retryAt, policy.maxAttempts())) {
                destination.stop(OUTCOME_UNKNOWN);
                audit(alert.isNotificationManualUsed() ? "NOTIFICATION_MANUAL_EXPIRED" : "NOTIFICATION_EXPIRED",
                        "FAILED", "alertId=" + id + ";attempt=" + alert.getNotificationAttemptCount());
                recovered++;
            }
        }
        return recovered;
    }

    public Optional<Attempt> beginManual(NotificationManualRequest request) {
        Objects.requireNonNull(request, "request");
        if (!policy.enabled()) return Optional.empty();
        var destination = lockDestination();
        if (!destination.canSend(now()) || hasProcessing()) return Optional.empty();
        var alert = alerts.findForNotificationResult(request.alertId()).orElseThrow();
        // Formatting failure consumes no manual permission and sends nothing.
        String message = formatter.format(alert);
        Instant now = now();
        if (!alert.claimNotificationManually(now, policy.leaseDuration())) return Optional.empty();
        destination.deferUntil(now.plus(policy.minimumSendInterval()));
        audit("NOTIFICATION_MANUAL_STARTED", "PROCESSING", "alertId=" + request.alertId()
                + ";attempt=" + alert.getNotificationAttemptCount() + ";operator=" + request.operatorId()
                + ";reason=" + request.reason());
        return Optional.of(new Attempt(alert.getId(), alert.getNotificationAttemptCount(), message));
    }

    public boolean recoverManually(NotificationManualRequest request) {
        Objects.requireNonNull(request, "request");
        if (!policy.enabled()) return false;
        var destination = lockDestination();
        var alert = alerts.findForNotificationResult(request.alertId()).orElseThrow();
        Instant now = now();
        Instant retryAt = alert.isNotificationManualUsed() || alert.getNotificationAttemptCount() == 0 ? null
                : policy.nextRetryAt(alert.getNotificationAttemptCount(), now).orElse(null);
        if (!alert.expireNotification(now, retryAt, policy.maxAttempts())) return false;
        destination.stop(OUTCOME_UNKNOWN);
        audit(alert.isNotificationManualUsed() ? "NOTIFICATION_MANUAL_EXPIRED" : "NOTIFICATION_EXPIRED",
                "FAILED", "alertId=" + request.alertId() + ";attempt=" + alert.getNotificationAttemptCount()
                        + ";operator=" + request.operatorId() + ";reason=" + request.reason());
        return true;
    }

    public void resumeDestination(NotificationManualRequest request) {
        Objects.requireNonNull(request, "request");
        if (!policy.enabled()) throw new IllegalStateException("Notifications disabled");
        var destination = lockDestination();
        if (hasProcessing()) throw new IllegalStateException("Unresolved notification processing remains");
        if (!alerts.existsById(request.alertId())) throw new IllegalStateException("Review alert missing");
        destination.resume(); // Never clear persisted cooldown, even after operator authorization.
        audit("NOTIFICATION_DESTINATION_RESUMED", "COMPLETED",
                "alertId=" + request.alertId() + ";operator=" + request.operatorId() + ";reason=" + request.reason());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true, timeout = 10)
    public NotificationStatus inspectAttempt(Attempt attempt) {
        return alerts.findById(attempt.alertId())
                .filter(alert -> alert.getNotificationAttemptCount() == attempt.number())
                .map(alert -> alert.getNotificationStatus()).orElse(null);
    }

    private boolean hasProcessing() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM fraud_alert WHERE notification_status = 'PROCESSING')", Boolean.class));
    }

    private void audit(String event, String status, String summary) {
        // Same DataSource/transaction as the state mutation; never use the REQUIRES_NEW audit service here.
        if (jdbc.update("""
                INSERT INTO audit_log (event_type, processing_status, error_message, created_at)
                VALUES (?, ?, ?, clock_timestamp())
                """, event, status, summary) != 1) throw new IllegalStateException("Notification audit not stored");
    }

    private NotificationDestination lockDestination() {
        jdbc.execute("SET LOCAL lock_timeout = '1s'");
        return destinations.lockSlack().orElseThrow(() -> new IllegalStateException("Notification destination missing"));
    }
    private Instant now() {
        return jdbc.queryForObject("SELECT clock_timestamp()", (row, index) -> row.getTimestamp(1).toInstant());
    }
}
