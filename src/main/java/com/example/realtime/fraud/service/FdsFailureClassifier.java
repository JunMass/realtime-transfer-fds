package com.example.realtime.fraud.service;

import com.example.realtime.transfer.domain.FdsFailure;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisCommandTimeoutException;
import io.lettuce.core.RedisConnectionException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.transaction.TransactionSystemException;
import java.sql.SQLException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Narrow cause allowlist; never persist raw exception messages or guess commit outcomes. */
public class FdsFailureClassifier {
    public FdsFailure classify(Throwable failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        FdsFailure result = FdsFailure.FDS_PROCESSING_FAILED;
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof TransactionSystemException) return FdsFailure.FDS_OUTCOME_UNKNOWN;
            if (cause instanceof SQLException sql) {
                String state = sql.getSQLState();
                if ("08006".equals(state) || "08007".equals(state) || "40003".equals(state)) {
                    return FdsFailure.FDS_OUTCOME_UNKNOWN;
                }
                if (Set.of("40001", "40P01", "55P03", "08001").contains(state == null ? "" : state)) {
                    result = FdsFailure.FDS_DB_TRANSIENT;
                } else {
                    return FdsFailure.FDS_PROCESSING_FAILED;
                }
            }
            if (cause instanceof RedisCommandExecutionException redis) {
                String code = redis.getMessage() == null ? "" : redis.getMessage();
                // Redis error_reply adds the protocol ERR prefix; still accept only an exact known code.
                if (code.startsWith("ERR ")) code = code.substring(4);
                return switch (code) {
                    case "FDS_EVENT_TOO_OLD" -> FdsFailure.FDS_EVENT_TOO_OLD;
                    case "FDS_FUTURE_EVENT" -> FdsFailure.FDS_EVENT_IN_FUTURE;
                    case "FDS_CAPACITY_EXCEEDED" -> FdsFailure.FDS_CAPACITY_EXCEEDED;
                    case "FDS_WRONG_KEY_TYPE", "FDS_PARTIAL_HISTORY", "FDS_HISTORY_METADATA_MISMATCH",
                         "FDS_TRANSFER_CONFLICT" -> FdsFailure.FDS_HISTORY_INVALID;
                    default -> FdsFailure.FDS_PROCESSING_FAILED;
                };
            }
            if (cause instanceof RedisConnectionFailureException || cause instanceof RedisConnectionException
                    || cause instanceof RedisCommandTimeoutException) result = FdsFailure.FDS_REDIS_UNAVAILABLE;
        }
        return result;
    }
}
