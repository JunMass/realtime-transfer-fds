package com.example.realtime.fraud.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class FdsRecoverySchedulerTest {
    final FdsRecoveryCandidates candidates = mock(FdsRecoveryCandidates.class);
    final FdsProcessingService processing = mock(FdsProcessingService.class);

    @Test void observationTracksScanNotIndividualBusinessSuccessAndRecoversAfterFailure() {
        var scheduler = new FdsRecoveryScheduler(candidates, processing, policy(true, 20));
        assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.NEVER_RUN);
        when(candidates.find()).thenAnswer(call -> {
            assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.RUNNING);
            assertThat(scheduler.observation().startedAt()).isNotNull();
            return List.of();
        });
        scheduler.scan();
        var completed = scheduler.observation();
        assertThat(completed.state()).isEqualTo(FdsRecoveryScheduler.ScanState.COMPLETED);
        assertThat(completed.finishedAt()).isNotNull();
        assertThat(completed.lastCompletedAt()).isEqualTo(completed.finishedAt());
        doThrow(new IllegalStateException("secret")).when(candidates).find();
        scheduler.scan();
        assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.FAILED);
        assertThat(scheduler.observation().lastCompletedAt()).isEqualTo(completed.lastCompletedAt());
        assertThat(scheduler.observation().toString()).doesNotContain("secret");
        doReturn(List.of()).when(candidates).find();
        scheduler.scan();
        assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.COMPLETED);
    }

    @Test void itemFailureAndLastItemInterruptAreNotReportedAsCompletedScan() {
        var scheduler = new FdsRecoveryScheduler(candidates, processing, policy(true, 20));
        when(candidates.find()).thenReturn(List.of(1L));
        doThrow(new IllegalStateException("secret")).when(processing).recover(1L);
        scheduler.scan();
        assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.FAILED);
        assertThat(scheduler.observation().lastCompletedAt()).isNull();
        doAnswer(call -> { Thread.currentThread().interrupt(); return null; }).when(processing).recover(1L);
        try {
            scheduler.scan();
            assertThat(scheduler.observation().state()).isEqualTo(FdsRecoveryScheduler.ScanState.INTERRUPTED);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally { Thread.interrupted(); }
    }

    static FdsRecoveryProperties policy(boolean enabled, int size) {
        return new FdsRecoveryProperties(enabled, Duration.ofSeconds(30), size, Duration.ofSeconds(30),
                Duration.ofSeconds(60), 3, List.of(Duration.ofSeconds(30), Duration.ofSeconds(60)));
    }

    @Test void drainsBacklogAndStopsOnRepeatedPage() {
        when(candidates.find()).thenReturn(List.of(1L, 2L)).thenReturn(List.of(2L, 3L));
        new FdsRecoveryScheduler(candidates, processing, policy(true, 2)).scan();
        verify(candidates, times(3)).find();
        for (long id = 1; id <= 3; id++) verify(processing).recover(id);
        verifyNoMoreInteractions(processing);
    }

    @Test void disabledAndEmptyScanDoNotProcess() {
        new FdsRecoveryScheduler(candidates, processing, policy(false, 20)).scan();
        verifyNoInteractions(candidates, processing);
        when(candidates.find()).thenReturn(List.of());
        new FdsRecoveryScheduler(candidates, processing, policy(true, 20)).scan();
        verifyNoInteractions(processing);
    }

    @Test void respectsBatchLimitAndContinuesAfterOneFailureInOrder() {
        when(candidates.find()).thenReturn(List.of(1L, 2L, 3L, 4L));
        doThrow(new IllegalStateException("secret must not be logged")).when(processing).recover(1L);
        new FdsRecoveryScheduler(candidates, processing, policy(true, 3)).scan();
        var order = inOrder(processing);
        order.verify(processing).recover(1L);
        order.verify(processing).recover(2L);
        order.verify(processing).recover(3L);
        verifyNoMoreInteractions(processing);
    }

    @Test void queryFailureDoesNotProcessAndNextScanCanSucceed() {
        when(candidates.find()).thenThrow(new IllegalStateException("db unavailable")).thenReturn(List.of(2L));
        var scheduler = new FdsRecoveryScheduler(candidates, processing, policy(true, 20));
        scheduler.scan();
        verifyNoInteractions(processing);
        scheduler.scan();
        verify(processing).recover(2L);
    }

    @Test void shutdownInterruptStopsRemainingRowsAndIsPreserved() {
        when(candidates.find()).thenReturn(List.of(1L, 2L));
        doAnswer(call -> { Thread.currentThread().interrupt(); return null; }).when(processing).recover(1L);
        try {
            var scheduler = new FdsRecoveryScheduler(candidates, processing, policy(true, 20));
            scheduler.scan();
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
            scheduler.scan();
            verify(candidates).find();
            verify(processing).recover(1L);
            verify(processing, never()).recover(2L);
        } finally {
            Thread.interrupted();
        }
    }

    @Test void candidateQueryBindsValidatedPolicyWithoutFilteringOutTerminalizationCandidates() {
        var jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(FdsRecoveryCandidates.SQL, Long.class, 30000L,
                "FDS_REDIS_UNAVAILABLE", "FDS_DB_TRANSIENT", 20)).thenReturn(List.of(8L, 9L));
        assertThat(new FdsRecoveryCandidates(jdbc, policy(true, 20)).find()).containsExactly(8L, 9L);
        verify(jdbc).queryForList(FdsRecoveryCandidates.SQL, Long.class, 30000L,
                "FDS_REDIS_UNAVAILABLE", "FDS_DB_TRANSIENT", 20);
        // SQL contract inspection only; PostgreSQL execution belongs to stage-end integration tests.
        assertThat(FdsRecoveryCandidates.SQL).contains("status = 'COMPLETED'", "fds_lease_until IS NOT NULL",
                "fds_started_at IS NOT NULL", "statement_timestamp()", "ORDER BY completed_at, id", "LIMIT ?")
                .doesNotContain("fds_attempt_count", "FOR UPDATE");
    }

    @Test void disabledCandidatesDoNotAccessDatabase() {
        var jdbc = mock(JdbcTemplate.class);
        assertThat(new FdsRecoveryCandidates(jdbc, policy(false, 20)).find()).isEmpty();
        verifyNoInteractions(jdbc);
    }

    @Test void transactionBoundariesAreDeclared() throws Exception {
        var read = FdsRecoveryCandidates.class.getMethod("find").getAnnotation(Transactional.class);
        assertThat(read.propagation()).isEqualTo(Propagation.REQUIRES_NEW);
        assertThat(read.readOnly()).isTrue();
        assertThat(read.timeout()).isEqualTo(10);
        assertThat(FdsRecoveryScheduler.class.getMethod("scan").getAnnotation(Transactional.class).propagation())
                .isEqualTo(Propagation.NOT_SUPPORTED);
    }
}
