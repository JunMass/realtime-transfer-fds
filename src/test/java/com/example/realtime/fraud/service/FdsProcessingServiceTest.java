package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.domain.FdsFailure;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsProcessingServiceTest {
    final FdsStateService states = mock(FdsStateService.class);
    final RedisFdsWindowStore windows = mock(RedisFdsWindowStore.class);
    final FdsProcessingService service = new FdsProcessingService(states, windows);
    final TransferCompletedEvent event = new TransferCompletedEvent(UUID.randomUUID(), 1, 1,
            UUID.randomUUID(), 2, 3, BigDecimal.TEN, Instant.parse("2026-09-26T00:00:00Z"));
    final FdsStateService.Attempt attempt = new FdsStateService.Attempt(event, 1);

    @Test void processesClaimedCanonicalEventInOrder() {
        var snapshot = mock(FdsWindowSnapshot.class);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        service.process(event);
        var order = inOrder(states, windows);
        order.verify(states).begin(event);
        order.verify(windows).recordAndSnapshot(event);
        order.verify(states).finish(attempt, snapshot);
        verify(states, never()).fail(any(), any());
    }

    @Test void skippedClaimDoesNotTouchRedis() {
        when(states.begin(event)).thenReturn(Optional.empty());
        service.process(event);
        verifyNoInteractions(windows);
        verify(states, never()).finish(any(), any());
    }

    @Test void redisFailureRecordsFailureAndPropagates() {
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        var failure = new IllegalStateException("redis");
        when(windows.recordAndSnapshot(event)).thenThrow(failure);
        assertThatThrownBy(() -> service.process(event)).isSameAs(failure);
        verify(states).fail(attempt, FdsFailure.FDS_PROCESSING_FAILED);
        verify(states, never()).finish(any(), any());
    }

    @Test void saveFailureRecordsFailureAndPreservesRecordingError() {
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        var snapshot = mock(FdsWindowSnapshot.class);
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        var failure = new IllegalStateException("save");
        var recording = new IllegalStateException("recording");
        doThrow(failure).when(states).finish(attempt, snapshot);
        doThrow(recording).when(states).fail(attempt, FdsFailure.FDS_PROCESSING_FAILED);
        assertThatThrownBy(() -> service.process(event)).isSameAs(failure);
        assertThat(failure.getSuppressed()).containsExactly(recording);
    }

    @Test void uncertainBeginFailureDoesNotGuessOwnership() {
        when(states.begin(event)).thenThrow(new IllegalStateException("commit unknown"));
        assertThatThrownBy(() -> service.process(event)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(windows);
        verify(states, never()).fail(any(), any());
    }

    @Test void orchestrationSuspendsOuterTransaction() throws Exception {
        assertThat(FdsProcessingService.class.getMethod("process", TransferCompletedEvent.class)
                .getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
        assertThat(FdsProcessingService.class.getMethod("recover", long.class)
                .getAnnotation(Transactional.class).propagation()).isEqualTo(Propagation.NOT_SUPPORTED);
    }

    @Test void recoveryUsesSameExecutionPathAndClassifiesTransientFailure() {
        when(states.beginRecovery(1)).thenReturn(Optional.of(attempt));
        var failure = new org.springframework.data.redis.RedisConnectionFailureException("hidden");
        when(windows.recordAndSnapshot(event)).thenThrow(failure);
        assertThatThrownBy(() -> service.recover(1)).isSameAs(failure);
        verify(states).fail(attempt, FdsFailure.FDS_REDIS_UNAVAILABLE);
        verify(states, never()).begin(any());
    }

    @Test void manualUsesSharedExecutionAndRejectedClaimDoesNotTouchRedis() {
        var request = new FdsManualRequest(1, "operator", FdsManualRequest.Reason.REDIS_RESTORED);
        when(states.beginManual(request)).thenReturn(Optional.empty());
        assertThat(service.recoverManually(request)).isFalse();
        verifyNoInteractions(windows);
        when(states.beginManual(request)).thenReturn(Optional.of(attempt));
        var snapshot = mock(FdsWindowSnapshot.class);
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        assertThat(service.recoverManually(request)).isTrue();
        verify(states).finish(attempt, snapshot);
    }

    @Test void skippedOrUncertainRecoveryDoesNotExecuteOrGuessFailure() {
        when(states.beginRecovery(1)).thenReturn(Optional.empty());
        service.recover(1);
        when(states.beginRecovery(1)).thenThrow(new IllegalStateException("commit unknown"));
        assertThatThrownBy(() -> service.recover(1)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(windows);
        verify(states, never()).fail(any(), any());
    }
}
