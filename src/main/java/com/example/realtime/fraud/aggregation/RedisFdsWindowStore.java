package com.example.realtime.fraud.aggregation;

import com.example.realtime.transfer.event.TransferCompletedEvent;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class RedisFdsWindowStore {
    private static final DefaultRedisScript<List<?>> SCRIPT = script();

    private static DefaultRedisScript<List<?>> script() {
        var script = new DefaultRedisScript<List<?>>();
        script.setLocation(new ClassPathResource("redis/fds-window.lua"));
        script.setResultType(listResultType());
        return script;
    }

    // Java has no List<?>.class literal. Spring uses only the raw class to pick the Redis reply type.
    @SuppressWarnings("unchecked")
    private static Class<List<?>> listResultType() {
        return (Class<List<?>>) (Class<?>) List.class;
    }
    private final StringRedisTemplate redis;
    private final FdsAggregationProperties policy;
    private final FdsWindowCalculator calculator = new FdsWindowCalculator();

    public RedisFdsWindowStore(StringRedisTemplate redis, FdsAggregationProperties policy) {
        this.redis = redis;
        this.policy = policy;
    }

    /** Caller must supply a verified committed transfer with the database's canonical completion time. */
    public FdsWindowSnapshot recordAndSnapshot(TransferCompletedEvent event) {
        long time = event.completedAt().toEpochMilli();
        if (time < 0 || time > 9_007_199_254_740_991L) throw new IllegalArgumentException("Unsupported completion time");
        String amount = FdsWindowCalculator.canonicalAmount(event.amount()).toPlainString();
        String prefix = "fds:{" + event.sourceAccountId() + "}:";
        List<String> keys = List.of(prefix + "transfers", prefix + "amounts", prefix + "recipients", prefix + "meta");
        // Fingerprint prevents mixed window/retention policies on an existing account history.
        String signature = "v1|" + policy.frequencyWindow().toMillis() + "|" + policy.amountWindow().toMillis()
                + "|" + policy.recipientWindow().toMillis() + "|" + policy.allowedLateness().toMillis()
                + "|" + policy.retention().toMillis();
        List<?> result = redis.execute(SCRIPT, keys, Long.toString(event.transferId()), Long.toString(time),
                amount, Long.toString(event.targetAccountId()), Long.toString(policy.allowedLateness().toMillis()),
                Long.toString(policy.retention().toMillis()), Long.toString(policy.idleTtl().toMillis()),
                Integer.toString(policy.maxEntries()), Long.toString(policy.largestWindowMillis()), signature);
        if (result != null && result.size() == 3 && "FULL".equals(result.get(2))) {
            // Never treat the current event alone as a verified window.
            var current = new FdsWindowCalculator.Entry(event.transferId(), time, event.amount(), event.targetAccountId());
            return calculator.calculate(event.transferId(), event.sourceAccountId(), time,
                    Long.parseLong((String) result.get(0)), Long.parseLong((String) result.get(1)),
                    List.of(current), policy).incomplete();
        }
        boolean gap = result != null && result.size() >= 3 && "GAP".equals(result.get(2));
        int firstEntry = gap ? 3 : 2;
        if (result == null || result.size() < firstEntry || (result.size() - firstEntry) % 4 != 0) {
            throw new IllegalStateException("Invalid Redis FDS snapshot");
        }
        long now = Long.parseLong((String) result.get(0));
        long historyStart = Long.parseLong((String) result.get(1));
        var entries = new ArrayList<FdsWindowCalculator.Entry>();
        for (int i = firstEntry; i < result.size(); i += 4) {
            entries.add(new FdsWindowCalculator.Entry(Long.parseLong((String) result.get(i)),
                    Long.parseLong((String) result.get(i + 1)), new BigDecimal((String) result.get(i + 2)),
                    Long.parseLong((String) result.get(i + 3))));
        }
        var observed = calculator.calculate(event.transferId(), event.sourceAccountId(),
                time, now, historyStart, entries, policy);
        return gap ? observed.incomplete() : observed;
    }
}
