package com.example.realtime.fraud.service;

import com.example.realtime.transfer.domain.FdsFailure;
import io.lettuce.core.RedisCommandExecutionException;
import io.lettuce.core.RedisCommandTimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.transaction.TransactionSystemException;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.*;

class FdsFailureClassifierTest {
    final FdsFailureClassifier classifier = new FdsFailureClassifier();

    @Test void recognizesWrappedRedisConnectionAndTimeoutNotGenericMessage() {
        assertThat(classifier.classify(new RuntimeException(new RedisConnectionFailureException("hidden"))))
                .isEqualTo(FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(classifier.classify(new RedisCommandTimeoutException("hidden")))
                .isEqualTo(FdsFailure.FDS_REDIS_UNAVAILABLE);
        assertThat(classifier.classify(new IllegalStateException("FDS_REDIS_UNAVAILABLE password=secret")))
                .isEqualTo(FdsFailure.FDS_PROCESSING_FAILED);
    }

    @ParameterizedTest
    @CsvSource({"40001,FDS_DB_TRANSIENT", "40P01,FDS_DB_TRANSIENT", "55P03,FDS_DB_TRANSIENT",
            "08001,FDS_DB_TRANSIENT", "08006,FDS_OUTCOME_UNKNOWN", "08007,FDS_OUTCOME_UNKNOWN",
            "40003,FDS_OUTCOME_UNKNOWN", "23505,FDS_PROCESSING_FAILED", "XX000,FDS_PROCESSING_FAILED"})
    void usesNarrowSqlStateAllowlist(String state, FdsFailure expected) {
        assertThat(classifier.classify(new RuntimeException(new SQLException("hidden", state)))).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"FDS_EVENT_TOO_OLD,FDS_EVENT_TOO_OLD", "FDS_FUTURE_EVENT,FDS_EVENT_IN_FUTURE",
            "FDS_PARTIAL_HISTORY,FDS_HISTORY_INVALID", "FDS_TRANSFER_CONFLICT,FDS_HISTORY_INVALID",
            "FDS_WRONG_KEY_TYPE,FDS_HISTORY_INVALID", "FDS_HISTORY_METADATA_MISMATCH,FDS_HISTORY_INVALID",
            "FDS_CAPACITY_EXCEEDED,FDS_CAPACITY_EXCEEDED", "unexpected,FDS_PROCESSING_FAILED",
            "ERR FDS_WRONG_KEY_TYPE,FDS_HISTORY_INVALID", "ERR FDS_EVENT_TOO_OLD,FDS_EVENT_TOO_OLD",
            "ERR FDS_WRONG_KEY_TYPE secret,FDS_PROCESSING_FAILED"})
    void mapsOnlyKnownTypedRedisReplies(String reply, FdsFailure expected) {
        assertThat(classifier.classify(new RuntimeException(new RedisCommandExecutionException(reply)))).isEqualTo(expected);
        assertThat(expected.retryable()).isFalse();
    }

    @Test void unknownCommitOverridesRetryAndCauseCycleTerminates() {
        assertThat(classifier.classify(new TransactionSystemException("commit", new SQLException("hidden", "40001"))))
                .isEqualTo(FdsFailure.FDS_OUTCOME_UNKNOWN);
        var first = new RuntimeException();
        var second = new RuntimeException(first);
        first.initCause(second);
        assertThat(classifier.classify(first)).isEqualTo(FdsFailure.FDS_PROCESSING_FAILED);
        assertThat(classifier.classify(new SQLException("hidden", (String) null))).isEqualTo(FdsFailure.FDS_PROCESSING_FAILED);
    }
}
