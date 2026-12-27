package com.example.realtime.transfer.messaging.consumer;

import org.junit.jupiter.api.Test;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TransferConsumerRestartsTest {

    private static final Instant NOW = Instant.parse("2026-12-19T12:00:00Z");
    private static final List<Duration> DELAYS = List.of(Duration.ofSeconds(30), Duration.ofMinutes(2),
            Duration.ofMinutes(10));

    private final FakeScheduler scheduler = new FakeScheduler();
    private final MessageListenerContainer container = mock(MessageListenerContainer.class);
    private final AtomicBoolean shutDown = new AtomicBoolean();
    private final TransferConsumerRestarts restarts = restarts(container);

    private TransferConsumerRestarts restarts(MessageListenerContainer target) {
        return new TransferConsumerRestarts(DELAYS, () -> target, scheduler,
                Clock.fixed(NOW, ZoneOffset.UTC), () -> shutDown.set(true));
    }

    private ConsumerRecord<String, String> record(int partition, long offset) {
        return new ConsumerRecord<>("transfer-command", partition, offset, "key", "test");
    }

    private void progress(org.apache.kafka.clients.consumer.ConsumerRecord<?, ?> record) {
        restarts.processed(record, restarts.generation());
    }

    @Test void lateAckDuringRecordlessStop() {
        long before = restarts.generation();
        restarts.stopping(new IllegalStateException("recordless"));
        long waiting = restarts.generation();
        restarts.processed(record(1, 12), before);
        restarts.processed(record(1, 13), waiting);
        assertThat(scheduler.waiting()).isOne();
        scheduler.runNext();
        verify(container).start();
        restarts.processed(record(1, 12), before);
        restarts.processed(record(1, 13), waiting);
        assertThat(restarts.observe().used()).isOne();
        progress(record(1, 14));
        assertThat(restarts.observe().used()).isZero();
    }

    @Test
    void otherPartitionAndEarlierOffsetCannotKeepRestartingAPermanentlyFailedRecord() {
        for (Duration delay : DELAYS) {
            restarts.stopping(new IllegalStateException(), record(0, 7));
            assertThat(scheduler.lastDelay()).isEqualTo(delay);
            scheduler.runNext();
            progress(record(1, 7));
            progress(record(0, 6));
        }
        restarts.stopping(new IllegalStateException(), record(0, 7));
        assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.EXHAUSTED);
        progress(record(0, 7));
        assertThat(restarts.observe().used()).isZero();
    }

    @Test
    void everyBlockedPartitionMustProgress() {
        restarts.stopping(new IllegalStateException(), record(0, 7));
        scheduler.runNext();
        restarts.stopping(new IllegalStateException(), record(1, 8));
        scheduler.runNext();
        progress(record(1, 8));
        assertThat(restarts.observe().used()).isEqualTo(2);
        progress(record(0, 9));
        assertThat(restarts.observe().used()).isZero();
    }

    @Test
    void eachStopWaitsForTheNextDelayThenTheContainerStaysStopped() {
        for (Duration delay : DELAYS) {
            restarts.stopping(new IllegalStateException("unknown"));
            assertThat(scheduler.lastDelay()).isEqualTo(delay);
            assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.SCHEDULED);
            scheduler.runNext();
        }
        verify(container, times(3)).start();

        restarts.stopping(new IllegalStateException("still unknown"));

        assertThat(scheduler.waiting()).isZero();
        assertThat(restarts.observe()).isEqualTo(new TransferConsumerRestarts.Observation(
                TransferConsumerRestarts.Status.EXHAUSTED, 3, 3, null));
        verify(container, times(3)).start();
    }

    @Test
    void aRecordThatGetsThroughGivesTheNextStopEveryRestartAgain() {
        restarts.stopping(new IllegalStateException("first"));
        scheduler.runNext();
        restarts.stopping(new IllegalStateException("second"));
        scheduler.runNext();
        assertThat(restarts.observe().used()).isEqualTo(2);

        progress(record(0, 1));

        assertThat(restarts.observe()).isEqualTo(new TransferConsumerRestarts.Observation(
                TransferConsumerRestarts.Status.IDLE, 0, 3, null));
        restarts.stopping(new IllegalStateException("later"));
        assertThat(scheduler.lastDelay()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void aRecordThatGetsThroughAfterAManualStartClearsExhaustion() {
        for (int i = 0; i < DELAYS.size(); i++) {
            restarts.stopping(new IllegalStateException("stuck"));
            scheduler.runNext();
        }
        restarts.stopping(new IllegalStateException("stuck"));
        assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.EXHAUSTED);

        progress(record(0, 1));

        assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.IDLE);
    }

    @Test
    void observationTellsWhenTheRestartIsDue() {
        restarts.stopping(new IllegalStateException("unknown"));

        assertThat(restarts.observe()).isEqualTo(new TransferConsumerRestarts.Observation(
                TransferConsumerRestarts.Status.SCHEDULED, 1, 3, NOW.plusSeconds(30)));
    }

    @Test
    void aSecondStopReportWhileARestartWaitsDoesNotUseAnotherRestart() {
        restarts.stopping(new IllegalStateException("record failure"));
        restarts.stopping(new IllegalStateException("commit failure during the stop"));

        assertThat(scheduler.waiting()).isOne();
        assertThat(restarts.observe().used()).isOne();
    }

    @Test
    void aStopThatHasNotFinishedIsCheckedAgainWithoutUsingARestart() {
        @SuppressWarnings("unchecked")
        ConcurrentMessageListenerContainer<Object, Object> parent = mock(ConcurrentMessageListenerContainer.class);
        when(parent.isChildRunning()).thenReturn(true, false);
        var concurrentRestarts = restarts(parent);
        concurrentRestarts.stopping(new IllegalStateException("unknown"));

        scheduler.runNext();

        verify(parent, never()).start();
        assertThat(scheduler.lastDelay()).isEqualTo(TransferConsumerRestarts.STOPPING_RECHECK);
        assertThat(concurrentRestarts.observe().used()).isOne();
        scheduler.runNext();
        verify(parent).start();
        assertThat(concurrentRestarts.observe().used()).isOne();
    }

    @Test
    void aContainerStartedByHandIsLeftAlone() {
        restarts.stopping(new IllegalStateException("unknown"));
        when(container.isRunning()).thenReturn(true);

        scheduler.runNext();

        verify(container, never()).start();
    }

    @Test
    void aFailedStartCountsAsAnotherStop() {
        doThrow(new IllegalStateException("broker unreachable")).when(container).start();
        restarts.stopping(new IllegalStateException("unknown"));

        scheduler.runNext();

        assertThat(scheduler.lastDelay()).isEqualTo(Duration.ofMinutes(2));
        assertThat(restarts.observe().used()).isEqualTo(2);
    }

    @Test
    void closingTheApplicationCancelsTheWaitingRestartAndIgnoresLaterStops() {
        restarts.stopping(new IllegalStateException("unknown"));
        var waiting = scheduler.tasks.getFirst();

        restarts.onApplicationEvent(new ContextClosedEvent(new GenericApplicationContext()));
        waiting.task().run();
        restarts.stopping(new IllegalStateException("interrupted by the shutdown"));

        assertThat(waiting.future().isCancelled()).isTrue();
        verify(container, never()).start();
        assertThat(scheduler.tasks).hasSize(1);
        restarts.destroy();
        assertThat(shutDown).isTrue();
    }

    @Test
    void aMissingContainerIsNotStarted() {
        var missing = new TransferConsumerRestarts(DELAYS, () -> null, scheduler,
                Clock.fixed(NOW, ZoneOffset.UTC), () -> { });
        missing.stopping(new IllegalStateException("unknown"));

        scheduler.runNext();

        assertThat(scheduler.waiting()).isZero();
    }

    @Test
    void switchedOffNeverSchedules() {
        var off = TransferConsumerRestarts.off();

        off.stopping(new RuntimeException(new SQLException("schema mismatch", "42P01")));
        off.processed(record(0, 1), off.generation());

        assertThat(off.observe()).isEqualTo(new TransferConsumerRestarts.Observation(
                TransferConsumerRestarts.Status.DISABLED, 0, 0, null));
        assertThat(TransferConsumerRestarts.create(List.of(), () -> container).observe().status())
                .isEqualTo(TransferConsumerRestarts.Status.DISABLED);
    }

    @Test
    void delaysMustBePositiveShortAndFew() {
        assertThatThrownBy(() -> restartsWith(List.of(Duration.ZERO))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> restartsWith(List.of(Duration.ofSeconds(-1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> restartsWith(List.of(Duration.ofMinutes(61))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> restartsWith(Collections.nCopies(11, Duration.ofSeconds(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(restartsWith(Collections.nCopies(10, Duration.ofHours(1))).observe().limit()).isEqualTo(10);
    }

    private TransferConsumerRestarts restartsWith(List<Duration> delays) {
        return new TransferConsumerRestarts(delays, () -> container, scheduler, Clock.systemUTC(), () -> { });
    }

    private record Scheduled(Runnable task, Duration delay, CompletableFuture<Void> future) {
    }

    private static final class FakeScheduler implements TransferConsumerRestarts.Scheduler {
        private final List<Scheduled> tasks = new ArrayList<>();
        private int next;

        @Override
        public Future<?> schedule(Runnable task, Duration delay) {
            var scheduled = new Scheduled(task, delay, new CompletableFuture<>());
            tasks.add(scheduled);
            return scheduled.future();
        }

        Duration lastDelay() {
            return tasks.getLast().delay();
        }

        long waiting() {
            return tasks.subList(next, tasks.size()).stream().filter(t -> !t.future().isCancelled()).count();
        }

        void runNext() {
            var scheduled = tasks.get(next++);
            scheduled.task().run();
            scheduled.future().complete(null);
        }
    }
}
