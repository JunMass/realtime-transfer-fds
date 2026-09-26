package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.transfer.domain.AccountTransfer;
import com.example.realtime.transfer.domain.TransferStatus;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.repository.AccountTransferRepository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.util.Optional;

@Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
public class FdsStateService {
    public record Attempt(TransferCompletedEvent event, int number) { }
    private final AccountTransferRepository transfers;
    private final FraudAlertService alerts;

    public FdsStateService(AccountTransferRepository transfers, FraudAlertService alerts) {
        this.transfers = transfers;
        this.alerts = alerts;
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
        if (!transfer.beginFds()) return Optional.empty();
        // The DB is authoritative, including PostgreSQL timestamp precision; never trust event time for aggregation.
        var canonical = new TransferCompletedEvent(event.eventId(), event.eventVersion(), event.transferId(),
                transfer.getRequestId(), transfer.getSourceAccount().getId(), transfer.getTargetAccount().getId(),
                transfer.getAmount(), transfer.getCompletedAt());
        return Optional.of(new Attempt(canonical, transfer.getFdsAttemptCount()));
    }

    public void finish(Attempt attempt, FdsWindowSnapshot snapshot) {
        if (snapshot.transferId() != attempt.event().transferId()) {
            throw new IllegalArgumentException("Snapshot belongs to another transfer");
        }
        var transfer = locked(attempt.event().transferId());
        if (!transfer.ownsFdsAttempt(attempt.number())) {
            throw new IllegalStateException("FDS attempt no longer owns transfer");
        }
        alerts.saveMatchesInCurrentTransaction(snapshot);
        transfer.finishFds(attempt.number(), snapshot.historyStatus() == FdsWindowSnapshot.HistoryStatus.AVAILABLE
                ? null : "FDS_INSUFFICIENT_HISTORY");
    }

    public void fail(Attempt attempt) {
        var transfer = locked(attempt.event().transferId());
        if (transfer.ownsFdsAttempt(attempt.number())) {
            transfer.finishFds(attempt.number(), "FDS_PROCESSING_FAILED");
        }
    }

    private AccountTransfer locked(long id) {
        return transfers.findForFdsUpdate(id)
                .orElseThrow(() -> new IllegalStateException("FDS transfer not found"));
    }
}
