package com.example.realtime.transfer.messaging.consumer;

import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.SQLException;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransferMessageStateStoreTest {
    @Test void nowaitConflictIsNotAnExhaustibleBusinessRetry() {
        var jdbc = mock(JdbcTemplate.class);
        var store = new TransferMessageStateStore(jdbc);
        var id = new TransferMessageIdentity("g", "t", 0, 42);
        when(jdbc.queryForObject("SELECT state FROM transfer_message_state WHERE consumer_group = ? AND source_topic = ? AND source_partition = ? AND source_offset = ? FOR UPDATE NOWAIT",
                String.class, "g", "t", 0, 42L)).thenThrow(new CannotAcquireLockException("busy", new SQLException("busy", "55P03")));
        assertThatThrownBy(() -> store.lock(id)).isInstanceOf(TransferMessageBusyException.class)
                .satisfies(failure -> assertThat(new TransferFailureClassifier().classify(failure))
                        .isEqualTo(TransferFailureClassifier.FailureType.STOP));
    }

    @Test void invalidIdentityIsRejected() {
        assertThatThrownBy(() -> new TransferMessageIdentity(" ", "t", 0, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new TransferMessageIdentity("g", "t", 0, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void uncategorizedPostgresLockConflictAlsoStops() {
        var jdbc = mock(JdbcTemplate.class);
        var store = new TransferMessageStateStore(jdbc);
        when(jdbc.queryForObject(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.eq(String.class),
                org.mockito.ArgumentMatchers.eq("g"), org.mockito.ArgumentMatchers.eq("t"),
                org.mockito.ArgumentMatchers.eq(0), org.mockito.ArgumentMatchers.eq(42L)))
                .thenThrow(new org.springframework.jdbc.UncategorizedSQLException("lock", "SELECT ... FOR UPDATE NOWAIT",
                        new SQLException("busy", "55P03")));
        assertThatThrownBy(() -> store.lock(new TransferMessageIdentity("g", "t", 0, 42)))
                .isInstanceOf(TransferMessageBusyException.class)
                .satisfies(failure -> assertThat(new TransferFailureClassifier().classify(failure))
                        .isEqualTo(TransferFailureClassifier.FailureType.STOP));
    }
}
