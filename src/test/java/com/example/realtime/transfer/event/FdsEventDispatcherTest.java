package com.example.realtime.transfer.event;

import com.example.realtime.fraud.service.FdsProcessingService;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.mockito.Mockito.*;

@Timeout(15)
class FdsEventDispatcherTest {
    private final FdsProcessingService processing = mock(FdsProcessingService.class);
    private final FdsRecoveryScheduler recovery = mock(FdsRecoveryScheduler.class);

    @Test void requiresRecovery() {
        assertThatNullPointerException().isThrownBy(() -> new FdsEventDispatcher(processing, null));
    }

    @Test void blocksNeitherPublisherNorIndependentWorkerAndDrainsInSourceOrder() throws Exception {
        var first = event(1, 1);
        var second = event(2, 1);
        var independent = event(3, 2);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var otherDone = new CountDownLatch(1);
        doAnswer(call -> {
            started.countDown();
            release.await(10, TimeUnit.SECONDS);
            return null;
        }).when(processing).process(first);
        doAnswer(call -> { otherDone.countDown(); return null; }).when(processing).process(independent);
        try (var dispatcher = new FdsEventDispatcher(processing, recovery)) {
            try {
                dispatcher.submit(first);
                assertThat(started.await(3, TimeUnit.SECONDS)).isTrue();
                dispatcher.submit(second);
                dispatcher.submit(independent);
                assertThat(otherDone.await(3, TimeUnit.SECONDS)).isTrue();
                verify(processing, never()).process(second);
            } finally {
                release.countDown();
            }
        }
        var order = inOrder(processing);
        order.verify(processing).process(first);
        order.verify(processing).process(second);
    }

    @Test void workerSurvivesFailureAndShutdownDoesNotRunRejectedTasksOnPublisher() {
        var first = event(1, 1);
        var next = event(2, 1);
        var rejected = event(3, 1);
        doThrow(new IllegalStateException("private details")).when(processing).process(first);
        var dispatcher = new FdsEventDispatcher(processing, recovery);
        try (dispatcher) {
            dispatcher.submit(first);
            dispatcher.submit(next);
        }
        dispatcher.submit(rejected);
        verify(processing).process(next);
        verify(processing, never()).process(rejected);
    }

    @Test void saturationLeavesOverflowForRecoveryWithoutOvertakingQueuedWork() throws Exception {
        var first = event(1, 1);
        var overflow = event(6, 1);
        var release = new CountDownLatch(1);
        doAnswer(call -> { release.await(10, TimeUnit.SECONDS); return null; })
                .when(processing).process(first);
        try (var dispatcher = new FdsEventDispatcher(processing, recovery)) {
            try {
                dispatcher.submit(first);
                for (int i = 2; i <= 5; i++) dispatcher.submit(event(i, 1));
                dispatcher.submit(overflow);
            } finally {
                release.countDown();
            }
        }
        verify(processing, times(5)).process(any());
        verify(processing, never()).process(overflow);
    }

    private TransferCompletedEvent event(long id, long source) {
        return new TransferCompletedEvent(UUID.randomUUID(), 1, id, UUID.randomUUID(),
                source, 99L, BigDecimal.ONE, Instant.now());
    }
}
