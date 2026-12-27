package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Restarts the settlement container a few times after the error handler stopped it.
 *
 * <p>The stop itself does not change: the failed record is not acknowledged, so a restart delivers
 * the same record again and the usual idempotent path decides what to do with it. A cause that is
 * gone by then (a database or broker outage, a lock held by an older delivery) clears without an
 * operator. A cause that stays fails again and uses the next delay. When the delays run out, the
 * container stays stopped until an operator starts it.
 */
public class TransferConsumerRestarts implements ApplicationListener<ContextClosedEvent>, DisposableBean {

    public static final String DELAYS_PROPERTY = "app.kafka.consumer.transfer-command.restart-delays";
    static final int MAX_RESTARTS = 10;
    static final Duration MAX_DELAY = Duration.ofHours(1);
    /** How soon to look again when the stop has not finished yet. It does not use up a restart. */
    static final Duration STOPPING_RECHECK = Duration.ofSeconds(1);

    private static final Logger log = LoggerFactory.getLogger(TransferConsumerRestarts.class);

    public enum Status {
        /** Restarts are switched off; a stop waits for an operator, as before. */
        DISABLED,
        /** No restart is waiting. */
        IDLE,
        /** A restart is waiting for its delay. */
        SCHEDULED,
        /** Every restart was used without a record getting through; an operator has to look. */
        EXHAUSTED
    }

    /** What the info endpoint shows. {@code nextAt} is set only while a restart is waiting. */
    public record Observation(Status status, int used, int limit, Instant nextAt) {
    }

    interface Scheduler {
        Future<?> schedule(Runnable task, Duration delay);
    }

    private final List<Duration> delays;
    private final Supplier<MessageListenerContainer> container;
    private final Scheduler scheduler;
    private final Clock clock;
    private final Runnable shutdown;

    // A stopped listener can receive healthy partitions first on restart. Retain only coordinates,
    // never payloads. Each partition is ordered, so a later ACK also proves progress past its stop.
    private final Map<TopicPartition, Long> blocked = new HashMap<>();
    private long generation;
    private int used;
    private boolean exhausted;
    private boolean closing;
    private Future<?> pending;
    private Instant nextAt;

    TransferConsumerRestarts(List<Duration> delays, Supplier<MessageListenerContainer> container,
            Scheduler scheduler, Clock clock, Runnable shutdown) {
        this.delays = validated(delays);
        this.container = Objects.requireNonNull(container, "container");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.shutdown = Objects.requireNonNull(shutdown, "shutdown");
    }

    /** Uses one daemon thread, and only when restarts are switched on. */
    public static TransferConsumerRestarts create(List<Duration> delays,
            Supplier<MessageListenerContainer> container) {
        if (delays.isEmpty()) {
            return off();
        }
        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "transfer-consumer-restart");
            thread.setDaemon(true);
            return thread;
        });
        return new TransferConsumerRestarts(delays, container,
                (task, delay) -> executor.schedule(task, delay.toMillis(), TimeUnit.MILLISECONDS),
                Clock.systemUTC(), executor::shutdownNow);
    }

    /** No restarts: for listeners built by hand in tests, and for a configuration that switches them off. */
    public static TransferConsumerRestarts off() {
        return new TransferConsumerRestarts(List.of(), () -> null, (task, delay) -> {
            throw new IllegalStateException("Restarts are switched off");
        }, Clock.systemUTC(), () -> { });
    }

    void stopping(Throwable failure) {
        stopping(failure, null);
    }

    /** Only the first remaining record failed. Other partitions must not reset this stop. */
    void stopping(Throwable failure, ConsumerRecord<?, ?> failed) {
        synchronized (this) {
            if (closing) return;
            generation++;
            if (failed != null && !delays.isEmpty()) {
                blocked.merge(new TopicPartition(failed.topic(), failed.partition()), failed.offset(), Math::max);
            }
            if (pending != null) {
                return;
            }
            if (delays.isEmpty()) {
                log.error("Transfer consumer stopped after {}. Automatic restart is off; "
                        + "check the cause and start the listener by hand.", type(failure));
                return;
            }
            if (used >= delays.size()) {
                exhausted = true;
                log.error("Transfer consumer stopped after {} and all {} automatic restarts are used. "
                        + "It stays stopped; check the cause and start the listener by hand.",
                        type(failure), delays.size());
                return;
            }
            Duration delay = delays.get(used++);
            schedule(delay);
            log.error("Transfer consumer stopped after {}. Automatic restart {} of {} in {}.",
                    type(failure), used, delays.size(), delay);
        }
    }

    synchronized long generation() {
        return generation;
    }

    /** Only an ACK from work begun in the current generation can prove progress. */
    void processed(ConsumerRecord<?, ?> record, long startedIn) {
        synchronized (this) {
            if (closing || pending != null || startedIn != generation) return;
            if (used == 0 && !exhausted) {
                return;
            }
            if (!blocked.isEmpty()) {
                var partition = new TopicPartition(record.topic(), record.partition());
                Long failedOffset = blocked.get(partition);
                if (failedOffset == null || record.offset() < failedOffset) return;
                blocked.remove(partition);
                if (!blocked.isEmpty()) return;
            }
            used = 0;
            exhausted = false;
        }
    }

    public Observation observe() {
        synchronized (this) {
            Status status = delays.isEmpty() ? Status.DISABLED
                    : pending != null ? Status.SCHEDULED
                    : exhausted ? Status.EXHAUSTED
                    : Status.IDLE;
            return new Observation(status, used, delays.size(), nextAt);
        }
    }

    @Override
    public void onApplicationEvent(ContextClosedEvent event) {
        synchronized (this) {
            closing = true;
            cancelPending();
        }
    }

    @Override
    public void destroy() {
        shutdown.run();
    }

    void restart() {
        synchronized (this) {
            generation++;
            pending = null;
            nextAt = null;
            if (closing) {
                return;
            }
        }
        try {
            MessageListenerContainer current = container.get();
            if (current == null) {
                log.error("Transfer consumer container is missing; automatic restart skipped.");
                return;
            }
            if (current.isRunning()) {
                // Started by hand while the restart was waiting.
                log.info("Transfer consumer is already running; automatic restart skipped.");
                return;
            }
            if (current instanceof ConcurrentMessageListenerContainer<?, ?> concurrent && concurrent.isChildRunning()) {
                synchronized (this) {
                    if (!closing) {
                        schedule(STOPPING_RECHECK);
                    }
                }
                return;
            }
            current.start();
            log.warn("Transfer consumer restarted automatically ({} of {}).", used, delays.size());
        } catch (RuntimeException failure) {
            stopping(failure);
        }
    }

    private void schedule(Duration delay) {
        nextAt = clock.instant().plus(delay);
        pending = scheduler.schedule(this::restart, delay);
    }

    private void cancelPending() {
        if (pending != null) {
            pending.cancel(false);
            pending = null;
        }
        nextAt = null;
    }

    private static List<Duration> validated(List<Duration> delays) {
        List<Duration> copy = List.copyOf(Objects.requireNonNull(delays, "delays"));
        if (copy.size() > MAX_RESTARTS) {
            throw new IllegalArgumentException(DELAYS_PROPERTY + " allows at most " + MAX_RESTARTS + " delays");
        }
        for (Duration delay : copy) {
            if (delay.isNegative() || delay.isZero() || delay.compareTo(MAX_DELAY) > 0) {
                throw new IllegalArgumentException(DELAYS_PROPERTY + " delays must be above 0 and at most 1h");
            }
        }
        return copy;
    }

    /** Only the class name: exception messages can carry SQL or record details. */
    private static String type(Throwable failure) {
        Throwable root = failure;
        for (int depth = 0; depth < 20 && root.getCause() != null && root.getCause() != root; depth++) {
            root = root.getCause();
        }
        return root == failure ? failure.getClass().getSimpleName()
                : failure.getClass().getSimpleName() + " (cause " + root.getClass().getSimpleName() + ")";
    }
}
