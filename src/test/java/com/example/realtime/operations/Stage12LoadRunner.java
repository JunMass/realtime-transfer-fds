package com.example.realtime.operations;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static com.example.realtime.operations.Stage12Workload.*;

/** Bounded baseline load. Adapters must honor the supplied remaining I/O budget. */
final class Stage12LoadRunner {
    interface Gateway {
        int post(TransferCommand command, Duration budget) throws Exception;
        Snapshot read(Fixture fixture, Duration budget) throws Exception;
    }
    record Response(Integer status, long nanos) { }
    record Result(String status, int planned, int submitted, int unsubmitted,
                  Map<Integer, Long> httpStatuses, int transportUnknown, int uniqueCompleted, int unresolved,
                  int observationErrors, Boolean balancesMatch, boolean deadlineExceeded,
                  Distribution acceptedHttp, Distribution completionObserved,
                  double elapsedSeconds, double acceptedPerSecond, double completedPerSecond) { }

    private final Duration pollInterval;
    Stage12LoadRunner() { this(Duration.ofMillis(500)); }
    Stage12LoadRunner(Duration pollInterval) {
        if (pollInterval.isZero() || pollInterval.isNegative()) throw new IllegalArgumentException("Invalid interval");
        this.pollInterval = pollInterval;
    }

    Result run(Fixture fixture, int concurrency, Duration limit, Gateway gateway) throws InterruptedException {
        if (concurrency < 1 || concurrency > 8 || limit.isZero() || limit.isNegative()
                || limit.compareTo(Duration.ofSeconds(120)) > 0 || fixture.commands().isEmpty()
                || fixture.commands().size() > 200) throw new IllegalArgumentException("Invalid load bounds");
        long started = System.nanoTime();
        long deadline = started + limit.toNanos();
        var submissions = new AtomicInteger();
        var requestStarted = new ConcurrentHashMap<UUID, Long>();
        var responses = new ConcurrentLinkedQueue<Response>();
        var lastResponse = new AtomicLong(started);
        var executor = Executors.newFixedThreadPool(concurrency, runnable -> {
            var thread = new Thread(runnable, "stage12-load");
            thread.setDaemon(true);
            return thread;
        });
        var futures = new ArrayList<Future<?>>();
        var seen = new HashMap<UUID, Long>();
        Snapshot latest = null;
        int observationErrors = 0;
        boolean payloadMismatch = false;
        boolean finished = false;
        try {
            for (var command : fixture.commands()) futures.add(executor.submit(() -> {
                long begin = System.nanoTime();
                if (begin >= deadline || Thread.currentThread().isInterrupted()) return;
                requestStarted.putIfAbsent(command.requestId(), begin);
                submissions.incrementAndGet();
                Integer status = null;
                try {
                    status = gateway.post(command, remaining(deadline, Duration.ofSeconds(10)));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (Exception unavailable) {
                    // No response bodies, tokens, exception text or connection strings in reports.
                } finally {
                    long end = System.nanoTime();
                    responses.add(new Response(status, end - begin));
                    lastResponse.accumulateAndGet(end, Math::max);
                }
            }));
            while (System.nanoTime() < deadline) {
                try {
                    latest = gateway.read(fixture, remaining(deadline, Duration.ofSeconds(2)));
                    if (!payloadsMatch(fixture, latest)) { payloadMismatch = true; break; }
                    long observed = System.nanoTime();
                    for (var transfer : latest.completed()) {
                        var begin = requestStarted.get(transfer.requestId());
                        if (begin != null) seen.putIfAbsent(transfer.requestId(), observed - begin);
                    }
                    if (latest.completed().size() == fixture.commands().size()
                            && seen.size() == fixture.commands().size() && futures.stream().allMatch(Future::isDone)) {
                        finished = System.nanoTime() < deadline;
                        break;
                    }
                } catch (InterruptedException interrupted) {
                    throw interrupted;
                } catch (Exception unavailable) {
                    latest = null;
                    observationErrors++;
                }
                long wait = Math.min(pollInterval.toNanos(), deadline - System.nanoTime());
                if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait);
            }
        } finally {
            futures.forEach(future -> future.cancel(true));
            executor.shutdownNow();
            executor.awaitTermination(2, TimeUnit.SECONDS);
        }
        var completedResponses = List.copyOf(responses);
        var statuses = new TreeMap<Integer, Long>();
        var httpNanos = new ArrayList<Long>();
        for (var response : completedResponses) {
            if (response.status() != null) statuses.merge(response.status(), 1L, Long::sum);
            if (Objects.equals(response.status(), 202)) httpNanos.add(response.nanos());
        }
        int submitted = submissions.get();
        int unknown = submitted - statuses.values().stream().mapToInt(Long::intValue).sum();
        int count = fixture.commands().size();
        Boolean balanceMatch = finished && latest != null ? balancesMatch(fixture, latest) : null;
        boolean allAccepted = statuses.getOrDefault(202, 0L) == count;
        String status = payloadMismatch || Boolean.FALSE.equals(balanceMatch) ? "FAIL"
                : !finished || observationErrors > 0 ? "BLOCKED" : allAccepted ? "PASS" : "FAIL";
        double elapsed = (System.nanoTime() - started) / 1_000_000_000.0;
        double acceptWindow = Math.max(1, lastResponse.get() - started) / 1_000_000_000.0;
        return new Result(status, count, submitted, count - submitted, Map.copyOf(statuses), unknown,
                seen.size(), count - seen.size(), observationErrors, balanceMatch, !finished && !payloadMismatch,
                distribution(httpNanos), distribution(new ArrayList<>(seen.values())), elapsed,
                statuses.getOrDefault(202, 0L) / acceptWindow, seen.size() / elapsed);
    }

    private static Duration remaining(long deadline, Duration maximum) throws TimeoutException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new TimeoutException();
        return Duration.ofNanos(Math.min(remaining, maximum.toNanos()));
    }
}
