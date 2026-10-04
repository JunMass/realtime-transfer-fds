package com.example.realtime.operations;

import java.sql.ResultSet;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PendingBacklogObservationTest {
    final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    final PendingBacklogObservation observation = new PendingBacklogObservation(() -> jdbc);

    @ParameterizedTest
    @CsvSource({"0,0,false", "1,1,false", "1000,1000,false", "1001,1000,true"})
    void mapsEmptyExactAndCappedCounts(long rawCount, long displayedCount, boolean lowerBound) throws Exception {
        var rs = mock(ResultSet.class);
        var time = OffsetDateTime.parse("2026-10-02T03:00:00Z");
        when(rs.getLong("bounded_count")).thenReturn(rawCount);
        when(rs.getObject("oldest_age_seconds", Long.class)).thenReturn(rawCount == 0 ? null : 60L);
        when(rs.getObject("observed_at", OffsetDateTime.class)).thenReturn(time);
        var result = PendingBacklogObservation.MAPPER.mapRow(rs, 0);
        assertThat(result.status()).isEqualTo("AVAILABLE");
        assertThat(result.count()).isEqualTo(displayedCount);
        assertThat(result.countIsLowerBound()).isEqualTo(lowerBound);
        assertThat(result.oldestPendingAgeSeconds()).isEqualTo(rawCount == 0 ? null : 60L);
        assertThat(result.observedAt()).isEqualTo(time.toInstant());
    }

    @Test void onlyReadsEachPendingQueueAndKeepsOneFailureIndependent() {
        var success = new PendingBacklogObservation.Measurement("AVAILABLE", 2L, false, 12L,
                OffsetDateTime.parse("2026-10-02T03:00:00Z").toInstant());
        when(jdbc.queryForObject(PendingBacklogObservation.FDS_SQL, PendingBacklogObservation.MAPPER))
                .thenThrow(new IllegalStateException("secret database details"));
        when(jdbc.queryForObject(PendingBacklogObservation.NOTIFICATION_SQL, PendingBacklogObservation.MAPPER))
                .thenReturn(success);
        assertUnknown(observation.fds());
        assertThat(observation.notification()).isSameAs(success);
        verify(jdbc).queryForObject(PendingBacklogObservation.FDS_SQL, PendingBacklogObservation.MAPPER);
        verify(jdbc).queryForObject(PendingBacklogObservation.NOTIFICATION_SQL, PendingBacklogObservation.MAPPER);
        verifyNoMoreInteractions(jdbc);
    }

    @Test void missingDatabaseFailedAcquisitionAndMissingResultAreUnknownNotZero() {
        assertUnknown(new PendingBacklogObservation(() -> null).fds());
        assertUnknown(new PendingBacklogObservation(() -> { throw new IllegalStateException("secret"); }).notification());
        assertUnknown(observation.fds());
    }

    @Test void fixedQueriesLimitBeforeAggregatingAndOrderOldestFirstWithoutBusinessMutations() {
        assertThat(PendingBacklogObservation.FDS_SQL)
                .contains("FROM account_transfer", "status = 'COMPLETED' AND fds_status = 'PENDING'",
                        "ORDER BY completed_at ASC NULLS LAST, id ASC");
        assertThat(PendingBacklogObservation.NOTIFICATION_SQL)
                .contains("FROM fraud_alert", "WHERE notification_status = 'PENDING'",
                        "ORDER BY created_at ASC NULLS LAST, id ASC");
        for (var sql : new String[]{PendingBacklogObservation.FDS_SQL, PendingBacklogObservation.NOTIFICATION_SQL}) {
            assertThat(sql).contains("LIMIT 1001", "FROM (", "count(*)", "min(pending_at)",
                            "statement_timestamp()", "greatest(0", "THEN NULL")
                    .doesNotContain("FOR UPDATE", "INSERT", "DELETE", "FAILED", "PROCESSING");
        }
    }

    private static void assertUnknown(PendingBacklogObservation.Measurement value) {
        assertThat(value).isEqualTo(new PendingBacklogObservation.Measurement("UNKNOWN", null, null, null, null));
    }
}
