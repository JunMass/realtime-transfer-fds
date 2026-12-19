package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static com.example.realtime.transfer.messaging.consumer.TransferMessageStateStore.State.*;
import static com.example.realtime.transfer.messaging.recovery.TransferFailureRecoveryService.FINAL_FAILURE;

/** JpaTransactionManager shares the DataSource transaction with JdbcTemplate: lock and balances commit together. */
@Service
public class TransferMessageTransactions {
    private final TransferMessageStateStore states;
    private final AuditLogService audits;
    private final AuditLogRepository auditRepository;

    public TransferMessageTransactions(TransferMessageStateStore states, AuditLogService audits,
                                       AuditLogRepository auditRepository) {
        this.states = states;
        this.audits = audits;
        this.auditRepository = auditRepository;
    }

    /** Returns true when the message had no state row yet. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, timeout = 10)
    public boolean prepare(TransferMessageIdentity id) { return states.prepare(id); }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED,
            timeoutString = "${app.settlement.transaction-timeout-seconds:10}")
    public TransferMessageStateStore.State settle(TransferMessageIdentity id, TransferCommand command,
                                                 TransferCommandHandler handler) {
        var state = states.lock(id);
        if (state != OPEN) return state;
        handler.handle(command); // Settlement REQUIRED joins this transaction, including its event.
        states.finish(id, COMPLETED);
        return COMPLETED;
    }

    /** Caller has verified a committed transfer with the same payload after an uncertain outcome. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public TransferMessageStateStore.State confirmCompleted(TransferMessageIdentity id) {
        var state = states.lock(id);
        if (state == OPEN) {
            states.finish(id, COMPLETED);
            return COMPLETED;
        }
        return state;
    }

    /** Empty means a competing settlement already committed; do not publish a failure for it. */
    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED, timeout = 10)
    public Optional<AuditLog> recordFailure(AuditLog proposed) {
        if (!FINAL_FAILURE.equals(proposed.getEventType()) || !"FAILED".equals(proposed.getProcessingStatus())) {
            throw new IllegalArgumentException("Final failure audit required");
        }
        var id = identity(proposed);
        var state = states.lock(id);
        var existing = auditRepository.findMessageEvent(
                id.group(), id.topic(), id.topicId(), id.partition(), id.offset(), FINAL_FAILURE);
        if (state == COMPLETED) {
            if (existing.isPresent()) throw new IllegalStateException("Completed message has a failure audit");
            return Optional.empty();
        }
        if (state == FAILED && existing.isEmpty()) throw new IllegalStateException("Failed message has no failure audit");
        var failure = existing.orElseGet(() -> audits.saveMessageInCurrentTransaction(proposed));
        if (state == OPEN) states.finish(id, FAILED);
        return Optional.of(failure);
    }

    public static TransferMessageIdentity identity(AuditLog audit) {
        return new TransferMessageIdentity(audit.getConsumerGroup(), audit.getSourceTopic(),
                audit.getSourceTopicId(), audit.getSourcePartition(), audit.getSourceOffset());
    }
}
