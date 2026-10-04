package com.example.realtime.operations;

import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Set;

/** One read-only row, no lock/initialization/recovery/send. Uses database time for cooldown. */
public final class NotificationDestinationObservation {
    static final String SQL = """
            SELECT CASE WHEN stopped THEN 'STOPPED'
                        WHEN next_allowed_at > statement_timestamp() THEN 'COOLDOWN'
                        ELSE 'OPEN' END
            FROM notification_destination WHERE destination_key = 'SLACK'
            """;
    private final JdbcTemplate jdbc;

    public NotificationDestinationObservation(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public String state() {
        try {
            var rows = jdbc.queryForList(SQL, String.class);
            if (rows.isEmpty()) return "MISSING";
            if (rows.size() != 1 || !Set.of("STOPPED", "COOLDOWN", "OPEN").contains(rows.getFirst())) {
                return "UNKNOWN";
            }
            return rows.getFirst();
        } catch (RuntimeException failure) {
            return "UNKNOWN";
        }
    }
}
