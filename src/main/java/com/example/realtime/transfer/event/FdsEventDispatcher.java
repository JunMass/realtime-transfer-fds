package com.example.realtime.transfer.event;

import com.example.realtime.fraud.service.FdsProcessingService;
import com.example.realtime.fraud.service.FdsRecoveryScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Dispatch only committed events. The durable backlog is account_transfer, never this queue. */
@Component
@ConditionalOnProperty(name = "app.fds.async.enabled", havingValue = "true")
final class FdsEventDispatcher implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(FdsEventDispatcher.class);
    private final FdsProcessingService processing;
    private final ThreadPoolExecutor[] workers = new ThreadPoolExecutor[3];

    // Require the recovery scheduler at startup so a lost in-memory event remains recoverable.
    FdsEventDispatcher(FdsProcessingService processing, FdsRecoveryScheduler recovery) {
        this.processing = processing;
        java.util.Objects.requireNonNull(recovery, "Async FDS requires automatic recovery");
        for (int i = 0; i < workers.length; i++) {
            workers[i] = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(4), Thread.ofPlatform().name("fds-event-" + i).factory(),
                    FdsEventDispatcher::backpressure);
        }
    }

    // Never run ahead of queued events for this source account. Bound the consumer's wait.
    private static void backpressure(Runnable task, ThreadPoolExecutor worker) {
        try {
            if (!worker.isShutdown() && worker.getQueue().offer(task, 1, TimeUnit.SECONDS)) {
                if (!worker.isShutdown() || !worker.remove(task)) return;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        throw new RejectedExecutionException("FDS deferred to recovery");
    }

    void submit(TransferCompletedEvent event) {
        var worker = workers[Math.floorMod(event.sourceAccountId(), workers.length)];
        try {
            worker.execute(() -> {
                try {
                    processing.process(event);
                } catch (RuntimeException failure) {
                    log.error("FDS event failed transferId={} errorType={}",
                            event.transferId(), failure.getClass().getSimpleName());
                }
            });
        } catch (RejectedExecutionException rejected) {
            log.warn("FDS deferred to recovery transferId={}", event.transferId());
        }
    }

    @Override public void close() {
        for (var worker : workers) worker.shutdown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        for (var worker : workers) {
            try {
                if (!worker.awaitTermination(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                    worker.shutdownNow();
                }
            } catch (InterruptedException interrupted) {
                worker.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
