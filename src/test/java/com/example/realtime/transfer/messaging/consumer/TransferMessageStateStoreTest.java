package com.example.realtime.transfer.messaging.consumer;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransferMessageStateStoreTest {
    static final String TOPIC_ID = "Zn5tlfAjmGDui5eJn-Eb2g";

    @Test void nowaitConflictIsNotAnExhaustibleBusinessRetry() {
        var jdbc = mock(JdbcTemplate.class);
        var store = new TransferMessageStateStore(jdbc);
        var id = new TransferMessageIdentity("g", "t", TOPIC_ID, 0, 42);
        when(jdbc.queryForObject("SELECT state FROM transfer_message_state WHERE consumer_group = ? AND source_topic = ?"
                        + " AND source_topic_id = ? AND source_partition = ? AND source_offset = ? FOR UPDATE NOWAIT",
                String.class, "g", "t", TOPIC_ID, 0, 42L)).thenThrow(new CannotAcquireLockException("busy", new SQLException("busy", "55P03")));
        assertThatThrownBy(() -> store.lock(id)).isInstanceOf(TransferMessageBusyException.class)
                .satisfies(failure -> assertThat(new TransferFailureClassifier().classify(failure))
                        .isEqualTo(TransferFailureClassifier.FailureType.STOP));
    }

    @Test void invalidIdentityIsRejected() {
        assertThatThrownBy(() -> new TransferMessageIdentity(" ", "t", TOPIC_ID, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", TOPIC_ID, -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", TOPIC_ID, 0, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void identityNeedsARealKafkaTopicId() {
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", null, 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", "short", 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", "Zn5tlfAjmGDui5eJn+Eb2g", 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        // The zero ID belongs to rows written before V7; a live message never gets it.
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", TransferMessageIdentity.PRE_V7_TOPIC_ID, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void prepareTellsANewRowFromAnExistingOne() {
        var jdbc = mock(JdbcTemplate.class);
        var store = new TransferMessageStateStore(jdbc);
        var id = new TransferMessageIdentity("g", "t", TOPIC_ID, 0, 42);
        when(jdbc.update(org.mockito.ArgumentMatchers.contains("ON CONFLICT DO NOTHING"),
                org.mockito.ArgumentMatchers.eq("g"), org.mockito.ArgumentMatchers.eq("t"),
                org.mockito.ArgumentMatchers.eq(TOPIC_ID), org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq(42L))).thenReturn(1, 0);
        assertThat(store.prepare(id)).isTrue();
        assertThat(store.prepare(id)).isFalse();
    }

    @Test void uncategorizedPostgresLockConflictAlsoStops() {
        var jdbc = mock(JdbcTemplate.class);
        var store = new TransferMessageStateStore(jdbc);
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(String.class),
                org.mockito.ArgumentMatchers.eq("g"), org.mockito.ArgumentMatchers.eq("t"),
                org.mockito.ArgumentMatchers.eq(TOPIC_ID), org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq(42L)))
                .thenThrow(new org.springframework.jdbc.UncategorizedSQLException("lock", "SELECT ... FOR UPDATE NOWAIT",
                        new SQLException("busy", "55P03")));
        assertThatThrownBy(() -> store.lock(new TransferMessageIdentity("g", "t", TOPIC_ID, 0, 42)))
                .isInstanceOf(TransferMessageBusyException.class)
                .satisfies(failure -> assertThat(new TransferFailureClassifier().classify(failure))
                        .isEqualTo(TransferFailureClassifier.FailureType.STOP));
    }
}
