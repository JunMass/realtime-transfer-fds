package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.domain.FdsFailure;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

@Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
public class FdsStateService {
    public record Attempt(TransferCompletedEvent event, int number) { }
    private final AccountTransferRepository transfers;
    private final FraudAlertService alerts;
    private final JdbcTemplate jdbc;
    private final FdsRecoveryProperties policy;
    private final Duration allowedLateness;

    public FdsStateService(AccountTransferRepository transfers, FraudAlertService alerts,
                           JdbcTemplate jdbc, FdsRecoveryProperties policy, Duration allowedLateness) {
        this.transfers = transfers;
        this.alerts = alerts;
        this.jdbc = jdbc;
        this.policy = policy;
        this.allowedLateness = allowedLateness;
    }

    public Optional<Attempt> begin(TransferCompletedEvent event) {
        var transfer = locked(event.transferId());
        if (transfer.getStatus() != TransferStatus.COMPLETED || transfer.getCompletedAt() == null
                || !transfer.getRequestId().equals(event.requestId())
                || transfer.getSourceAccount().getId() != event.sourceAccountId()
                || transfer.getTargetAccount().getId() != event.targetAccountId()
                || transfer.getAmount().compareTo(event.amount()) != 0) {
            throw new IllegalStateException("Completed transfer does not match FDS event");
        }
        if (!claim(transfer, false)) return Optional.empty();
        // The DB is authoritative, including PostgreSQL timestamp precision; never trust event time for aggregation.
        var canonical = new TransferCompletedEvent(event.eventId(), event.eventVersion(), event.transferId(),
                transfer.getRequestId(), transfer.getSourceAccount().getId(), transfer.getTargetAccount().getId(),
                transfer.getAmount(), transfer.getCompletedAt());
        return Optional.of(new Attempt(canonical, transfer.getFdsAttemptCount()));
    }

    public Optional<Attempt> beginRecovery(long transferId) {
        if (!policy.enabled()) return Optional.empty();
        var candidate = transfers.findForFdsRecovery(transferId);
        if (candidate.isEmpty() || !claim(candidate.get(), true)) return Optional.empty();
        var transfer = candidate.get();
        var event = new TransferCompletedEvent(UUID.randomUUID(), TransferCompletedEvent.CURRENT_VERSION,
                transfer.getId(), transfer.getRequestId(), transfer.getSourceAccount().getId(),
                transfer.getTargetAccount().getId(), transfer.getAmount(), transfer.getCompletedAt());
        return Optional.of(new Attempt(event, transfer.getFdsAttemptCount()));
    }

    private boolean claim(AccountTransfer transfer, boolean recovery) {
        boolean wasProcessing = transfer.getFdsStatus() == com.example.realtime.transfer.domain.FdsStatus.PROCESSING;
        boolean claimed = transfer.claimFds(databaseNow(), policy.leaseDuration(), policy.pendingGrace(),
                allowedLateness, policy.maxAttempts(), recovery);
        if (wasProcessing && transfer.isFdsManualUsed() && transfer.getFdsStatus() == com.example.realtime.transfer.domain.FdsStatus.FAILED) {
            recordManualResult(transfer);
        }
        return claimed;
    }

    public Optional<Attempt> beginManual(FdsManualRequest request) {
        var transfer = locked(request.transferId());
        if (!transfer.claimManualFds(databaseNow(), policy.leaseDuration(), allowedLateness, policy.maxAttempts())) {
            return Optional.empty();
        }
        int inserted = jdbc.update("""
                INSERT INTO fds_manual_recovery
                (transfer_id, attempt_number, operator_id, reason_code, outcome, started_at)
                VALUES (?, ?, ?, ?, 'PROCESSING', ?)
                """, transfer.getId(), transfer.getFdsAttemptCount(), request.operatorId(), request.reason().name(),
                java.sql.Timestamp.from(transfer.getFdsStartedAt()));
        if (inserted != 1) throw new IllegalStateException("Manual start audit was not persisted");
        var event = new TransferCompletedEvent(UUID.randomUUID(), TransferCompletedEvent.CURRENT_VERSION,
                transfer.getId(), transfer.getRequestId(), transfer.getSourceAccount().getId(),
                transfer.getTargetAccount().getId(), transfer.getAmount(), transfer.getCompletedAt());
        return Optional.of(new Attempt(event, transfer.getFdsAttemptCount()));
    }

    private void recordManualResult(AccountTransfer transfer) {
        if (!transfer.isFdsManualUsed()) return;
        int updated = jdbc.update("""
                UPDATE fds_manual_recovery SET outcome = ?, failure_code = ?, finished_at = clock_timestamp()
                WHERE transfer_id = ? AND attempt_number = ? AND outcome = 'PROCESSING'
                """, transfer.getFdsStatus().name(), transfer.getFdsFailureReason(),
                transfer.getId(), transfer.getFdsAttemptCount());
        if (updated != 1) throw new IllegalStateException("Manual result audit was not persisted");
    }

    public void finish(Attempt attempt, FdsWindowSnapshot snapshot) {
        if (snapshot.transferId() != attempt.event().transferId()) {
            throw new IllegalArgumentException("Snapshot belongs to another transfer");
        }
        var transfer = locked(attempt.event().transferId());
        if (!transfer.ownsFdsAttempt(attempt.number(), databaseNow())) {
            throw new IllegalStateException("FDS attempt no longer owns transfer");
        }
        alerts.saveMatchesInCurrentTransaction(snapshot);
        transfer.finishFds(attempt.number(), databaseNow(), snapshot.historyStatus().complete()
                ? null : "FDS_INSUFFICIENT_HISTORY", null);
        recordManualResult(transfer);
    }

    public void fail(Attempt attempt) {
        fail(attempt, FdsFailure.FDS_PROCESSING_FAILED);
    }

    public void fail(Attempt attempt, FdsFailure failure) {
        var transfer = locked(attempt.event().transferId());
        Instant now = databaseNow();
        if (transfer.ownsFdsAttempt(attempt.number(), now)) {
            // Re-read committed state, but an unknown commit outcome is not proof of rollback.
            if (failure == FdsFailure.FDS_OUTCOME_UNKNOWN) return;
            Instant retryAt = failure.retryable() && !transfer.isFdsManualUsed()
                    ? policy.nextRetryAt(attempt.number(), now).orElse(null) : null;
            Instant deadline = transfer.getCompletedAt().plus(allowedLateness);
            // Preserve the actual cause when only the next attempt would be too late.
            if (retryAt != null && retryAt.isAfter(deadline)) retryAt = null;
            if (now.isAfter(deadline)) {
                failure = FdsFailure.FDS_EVENT_TOO_OLD;
                retryAt = null;
            }
            transfer.finishFds(attempt.number(), now, failure.name(), retryAt);
            recordManualResult(transfer);
        }
    }

    private Instant databaseNow() {
        // Unlike CURRENT_TIMESTAMP, this advances during row-lock waits and Alert writes.
        return jdbc.queryForObject("SELECT clock_timestamp()", (row, index) -> row.getTimestamp(1).toInstant());
    }

    private AccountTransfer locked(long id) {
        return transfers.findForFdsUpdate(id)
                .orElseThrow(() -> new IllegalStateException("FDS transfer not found"));
    }
}
