package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.audit.domain.AuditLog;
import com.example.realtime.audit.repository.AuditLogRepository;
import com.example.realtime.audit.service.AuditLogService;
import com.example.realtime.transfer.messaging.command.TransferCommand;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import static com.example.realtime.transfer.messaging.consumer.TransferMessageStateStore.State.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class TransferMessageTransactionsTest {
    private final TransferMessageStateStore states = mock(TransferMessageStateStore.class);
    private final AuditLogService audits = mock(AuditLogService.class);
    private final AuditLogRepository repository = mock(AuditLogRepository.class);
    private final TransferMessageTransactions service = new TransferMessageTransactions(states, audits, repository);
    private final TransferCommandHandler handler = mock(TransferCommandHandler.class);
    private final TransferMessageIdentity id = new TransferMessageIdentity("settlement", "transfer-command",
            TransferMessageStateStoreTest.TOPIC_ID, 0, 1);
    private final TransferCommand command = new TransferCommand(UUID.randomUUID(), 1L, 2L, BigDecimal.TEN);

    @Test void successfulSettlementFinishesOnlyAfterHandler() {
        when(states.lock(id)).thenReturn(OPEN);
        assertThat(service.settle(id, command, handler)).isEqualTo(COMPLETED);
        var order = inOrder(states, handler);
        order.verify(states).lock(id);
        order.verify(handler).handle(command);
        order.verify(states).finish(id, COMPLETED);
    }

    @Test void failedHandlerNeverWritesCompletedState() {
        when(states.lock(id)).thenReturn(OPEN);
        doThrow(new IllegalStateException()).when(handler).handle(command);
        assertThatThrownBy(() -> service.settle(id, command, handler)).isInstanceOf(IllegalStateException.class);
        verify(states, never()).finish(any(), any());
    }

    @Test void bothTerminalStatesSkipBusinessHandler() {
        when(states.lock(id)).thenReturn(COMPLETED, FAILED);
        assertThat(service.settle(id, command, handler)).isEqualTo(COMPLETED);
        assertThat(service.settle(id, command, handler)).isEqualTo(FAILED);
        verifyNoInteractions(handler);
        verify(states, never()).finish(any(), any());
    }

    @Test void completionWinsOverLateFailureDecision() {
        when(states.lock(id)).thenReturn(COMPLETED);
        assertThat(service.recordFailure(failure())).isEmpty();
        verifyNoInteractions(audits);
        verify(states, never()).finish(any(), any());
    }

    @Test void recheckedCompletionIsRecordedButNeverOverridesFailure() {
        when(states.lock(id)).thenReturn(OPEN, FAILED);
        assertThat(service.confirmCompleted(id)).isEqualTo(COMPLETED);
        assertThat(service.confirmCompleted(id)).isEqualTo(FAILED);
        verify(states, times(1)).finish(id, COMPLETED);
        verifyNoInteractions(handler, audits);
    }

    @Test void failureAuditUsesSameTransactionBeforeTerminalState() {
        when(states.lock(id)).thenReturn(OPEN);
        var failure = failure();
        when(audits.saveMessageInCurrentTransaction(failure)).thenReturn(failure);
        assertThat(service.recordFailure(failure)).contains(failure);
        var order = inOrder(states, audits);
        order.verify(states).lock(id);
        order.verify(audits).saveMessageInCurrentTransaction(failure);
        order.verify(states).finish(id, FAILED);
        verify(audits, never()).saveMessage(any());
    }

    @Test void concurrentFailureKeepsExistingDecision() {
        when(states.lock(id)).thenReturn(FAILED);
        var stored = failure();
        when(repository.findMessageEvent(
                id.group(), id.topic(), id.topicId(), id.partition(), id.offset(), "FINAL_FAILURE")).thenReturn(Optional.of(stored));
        assertThat(service.recordFailure(failure())).containsSame(stored);
        verifyNoInteractions(audits);
        verify(states, never()).finish(any(), any());
    }

    @Test void missingFailureAuditStops() {
        when(states.lock(id)).thenReturn(FAILED);
        assertThatThrownBy(() -> service.recordFailure(failure())).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(audits);
    }

    @Test void busyLockStopsBeforeBusinessOrFailureWrite() {
        when(states.lock(id)).thenThrow(new TransferMessageBusyException(null));
        assertThatThrownBy(() -> service.settle(id, command, handler)).isInstanceOf(TransferMessageBusyException.class);
        assertThatThrownBy(() -> service.recordFailure(failure())).isInstanceOf(TransferMessageBusyException.class);
        verifyNoInteractions(handler, audits, repository);
    }

    private AuditLog failure() {
        return AuditLog.recordMessage(null, command.requestId(), "FINAL_FAILURE", "FAILED", "RETRIES_EXHAUSTED",
                "Retry attempts exhausted", id.group(), id.topic(), id.topicId(), id.partition(), id.offset(), 3);
    }
}
