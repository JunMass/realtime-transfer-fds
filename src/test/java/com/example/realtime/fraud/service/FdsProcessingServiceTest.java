package com.example.realtime.fraud.service;

import com.example.realtime.fraud.aggregation.RedisFdsWindowStore;
import com.example.realtime.fraud.aggregation.FdsWindowSnapshot;
import com.example.realtime.transfer.event.TransferCompletedEvent;
import com.example.realtime.transfer.domain.FdsFailure;
import org.junit.jupiter.api.BeforeEach;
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
    final FdsHistoryVerifier history = mock(FdsHistoryVerifier.class);
    final io.micrometer.core.instrument.simple.SimpleMeterRegistry registry = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
    final FdsProcessingService service = new FdsProcessingService(states, windows, history,
            new com.example.realtime.operations.ProcessingMetrics(registry));
    final TransferCompletedEvent event = new TransferCompletedEvent(UUID.randomUUID(), 1, 1,
            UUID.randomUUID(), 2, 3, BigDecimal.TEN, Instant.parse("2026-09-26T00:00:00Z"));
    final FdsStateService.Attempt attempt = new FdsStateService.Attempt(event, 1);

    @BeforeEach void databaseCheckKeepsSnapshotUnlessStubbed() {
        when(history.verify(any())).thenAnswer(call -> call.getArgument(0));
    }

    private long count(String source, String outcome) {
        var timer = registry.find("fds.processing").tags("source", source, "outcome", outcome).timer();
        return timer == null ? 0 : timer.count();
    }

    /** Create before stubbing another call with it: nested stubbing is rejected by Mockito. */
    private FdsWindowSnapshot snapshot(FdsWindowSnapshot.HistoryStatus status) {
        var snapshot = mock(FdsWindowSnapshot.class);
        when(snapshot.historyStatus()).thenReturn(status);
        return snapshot;
    }

    @Test void metricsDistinguishSkippedWarmupAndFinishReturned() {
        when(states.begin(event)).thenReturn(Optional.empty());
        service.process(event);
        assertThat(count("EVENT", "SKIPPED")).isEqualTo(1);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        var snapshot = mock(FdsWindowSnapshot.class);
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        when(snapshot.historyStatus()).thenReturn(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        service.process(event);
        assertThat(count("EVENT", "INSUFFICIENT_HISTORY")).isEqualTo(1);
        assertThat(count("EVENT", "FINISH_RETURNED")).isZero();
        when(snapshot.historyStatus()).thenReturn(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
        service.process(event);
        assertThat(count("EVENT", "FINISH_RETURNED")).isEqualTo(1);
        assertThat(registry.getMeters()).allSatisfy(meter -> assertThat(meter.getId().toString())
                .doesNotContain(event.requestId().toString(), event.eventId().toString()));
    }

    @Test void metricsCountBeginAndFinishErrorsOnlyOnceWithoutClaimingCompletion() {
        when(states.beginRecovery(1)).thenThrow(new IllegalStateException("commit unknown"));
        assertThatThrownBy(() -> service.recover(1)).isInstanceOf(IllegalStateException.class);
        assertThat(count("RECOVERY", "ERROR")).isEqualTo(1);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        when(windows.recordAndSnapshot(event)).thenReturn(mock(FdsWindowSnapshot.class));
        doThrow(new IllegalStateException("commit unknown")).when(states).finish(any(), any());
        assertThatThrownBy(() -> service.process(event)).isInstanceOf(IllegalStateException.class);
        assertThat(count("EVENT", "ERROR")).isEqualTo(1);
        assertThat(count("EVENT", "FINISH_RETURNED")).isZero();
    }

    @Test void processesClaimedCanonicalEventInOrder() {
        var snapshot = snapshot(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        service.process(event);
        var order = inOrder(states, windows, history);
        order.verify(states).begin(event);
        order.verify(windows).recordAndSnapshot(event);
        order.verify(history).verify(snapshot);
        order.verify(states).finish(attempt, snapshot);
        verify(states, never()).fail(any(), any());
    }

    @Test void databaseVerifiedShortHistoryFinishesWithTheVerifiedSnapshot() {
        var warming = snapshot(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        var verified = snapshot(FdsWindowSnapshot.HistoryStatus.DATABASE_VERIFIED);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        when(windows.recordAndSnapshot(event)).thenReturn(warming);
        when(history.verify(warming)).thenReturn(verified);
        service.process(event);
        verify(states).finish(attempt, verified);
        verify(states, never()).finish(attempt, warming);
        assertThat(count("EVENT", "FINISH_RETURNED")).isEqualTo(1);
        assertThat(count("EVENT", "INSUFFICIENT_HISTORY")).isZero();
    }

    @Test void databaseCheckFailureIsRecordedLikeOtherFdsFailures() {
        var warming = snapshot(FdsWindowSnapshot.HistoryStatus.WARMING_UP);
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        when(windows.recordAndSnapshot(event)).thenReturn(warming);
        var failure = new IllegalStateException("history check");
        when(history.verify(warming)).thenThrow(failure);
        assertThatThrownBy(() -> service.process(event)).isSameAs(failure);
        verify(states).fail(attempt, FdsFailure.FDS_PROCESSING_FAILED);
        verify(states, never()).finish(any(), any());
    }

    @Test void skippedClaimDoesNotTouchRedis() {
        when(states.begin(event)).thenReturn(Optional.empty());
        service.process(event);
        verifyNoInteractions(windows, history);
        verify(states, never()).finish(any(), any());
    }

    @Test void redisFailureRecordsFailureAndPropagates() {
        when(states.begin(event)).thenReturn(Optional.of(attempt));
        var failure = new IllegalStateException("redis");
        when(windows.recordAndSnapshot(event)).thenThrow(failure);
        assertThatThrownBy(() -> service.process(event)).isSameAs(failure);
        verify(states).fail(attempt, FdsFailure.FDS_PROCESSING_FAILED);
        verify(states, never()).finish(any(), any());
        verifyNoInteractions(history);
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
        assertThat(count("MANUAL", "SKIPPED")).isEqualTo(1);
        verifyNoInteractions(windows);
        when(states.beginManual(request)).thenReturn(Optional.of(attempt));
        var snapshot = snapshot(FdsWindowSnapshot.HistoryStatus.AVAILABLE);
        when(windows.recordAndSnapshot(event)).thenReturn(snapshot);
        assertThat(service.recoverManually(request)).isTrue();
        assertThat(count("MANUAL", "FINISH_RETURNED")).isEqualTo(1);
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
