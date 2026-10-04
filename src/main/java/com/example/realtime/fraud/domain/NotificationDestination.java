package com.example.realtime.fraud.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;

/** One logical Slack destination. Never persist the secret webhook URL. */
@Entity
@Table(name = "notification_destination")
public class NotificationDestination {
    @Id
    @Column(name = "destination_key", length = 20)
    private String key;
    @Column(nullable = false)
    private boolean stopped;
    @Enumerated(EnumType.STRING)
    @Column(name = "stop_reason", length = 40)
    private NotificationFailure stopReason;
    @Column(name = "next_allowed_at")
    private Instant nextAllowedAt;

    protected NotificationDestination() { }
    public static NotificationDestination slack() {
        var destination = new NotificationDestination();
        destination.key = "SLACK";
        return destination;
    }

    public boolean canSend(Instant now) {
        Objects.requireNonNull(now, "now");
        return !stopped && (nextAllowedAt == null || !now.isBefore(nextAllowedAt));
    }

    /** Under row lock: never shorten a Retry-After or an already reserved send interval. */
    public void deferUntil(Instant until) {
        Objects.requireNonNull(until, "until");
        if (nextAllowedAt == null || until.isAfter(nextAllowedAt)) nextAllowedAt = until;
    }

    public void stop(NotificationFailure reason) {
        stopReason = Objects.requireNonNull(reason, "reason");
        stopped = true;
    }

    /** Authorization/audit belong to the later operator service; cooldown is never reset. */
    public void resume() {
        stopped = false;
        stopReason = null;
    }

    public String getKey() { return key; }
    public boolean isStopped() { return stopped; }
    public NotificationFailure getStopReason() { return stopReason; }
    public Instant getNextAllowedAt() { return nextAllowedAt; }
}
