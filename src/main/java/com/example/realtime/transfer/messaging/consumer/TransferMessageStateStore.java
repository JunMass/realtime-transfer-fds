package com.example.realtime.transfer.messaging.consumer;

import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class TransferMessageStateStore {
    public enum State { OPEN, COMPLETED, FAILED }
    private static final String ID = "consumer_group = ? AND source_topic = ? AND source_topic_id = ?"
            + " AND source_partition = ? AND source_offset = ?";
    private final JdbcTemplate jdbc;

    public TransferMessageStateStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    /** Returns true when this call created the row, false when the message already had one. */
    public boolean prepare(TransferMessageIdentity id) {
        jdbc.execute("SET LOCAL lock_timeout = '1s'");
        return jdbc.update("""
                INSERT INTO transfer_message_state
                    (consumer_group, source_topic, source_topic_id, source_partition, source_offset, state)
                VALUES (?, ?, ?, ?, ?, 'OPEN') ON CONFLICT DO NOTHING
                """, id.group(), id.topic(), id.topicId(), id.partition(), id.offset()) == 1;
    }

    public State lock(TransferMessageIdentity id) {
        try {
            return State.valueOf(jdbc.queryForObject(
                    "SELECT state FROM transfer_message_state WHERE " + ID + " FOR UPDATE NOWAIT",
                    String.class, id.group(), id.topic(), id.topicId(), id.partition(), id.offset()));
        } catch (DataAccessException failure) {
            // PostgreSQL 55P03 can arrive as UncategorizedSQLException, depending on the translator.
            // Keep message ownership contention out of the ordinary exhaustible lock retry policy.
            var visited = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Throwable, Boolean>());
            for (Throwable cause = failure; cause != null && visited.add(cause); cause = cause.getCause()) {
                if (cause instanceof CannotAcquireLockException
                        || cause instanceof java.sql.SQLException sql && "55P03".equals(sql.getSQLState())) {
                    throw new TransferMessageBusyException(failure);
                }
            }
            throw failure;
        }
    }

    public void finish(TransferMessageIdentity id, State state) {
        if (state == State.OPEN) throw new IllegalArgumentException("Terminal state required");
        int changed = jdbc.update("UPDATE transfer_message_state SET state = ? WHERE " + ID + " AND state = 'OPEN'",
                state.name(), id.group(), id.topic(), id.topicId(), id.partition(), id.offset());
        if (changed != 1) throw new IllegalStateException("Transfer message state changed unexpectedly");
    }
}
