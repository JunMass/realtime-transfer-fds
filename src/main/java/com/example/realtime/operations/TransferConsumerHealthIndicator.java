package com.example.realtime.operations;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import java.util.function.Supplier;

/** Local container state only: not proof of broker connectivity, assigned partitions or progress. */
public final class TransferConsumerHealthIndicator implements HealthIndicator {
    public enum State { DISABLED, MISSING, STOPPED, PAUSED, RUNNING, UNKNOWN }
    private final boolean enabled;
    private final Supplier<MessageListenerContainer> container;

    public TransferConsumerHealthIndicator(boolean enabled, Supplier<MessageListenerContainer> container) {
        this.enabled = enabled;
        this.container = container;
    }

    public State state() {
        if (!enabled) return State.DISABLED;
        try {
            var current = container.get();
            if (current == null) return State.MISSING;
            if (!current.isRunning()) return State.STOPPED;
            if (current.isPauseRequested() || current.isContainerPaused()) return State.PAUSED;
            // The concurrent parent may remain running after one child stops or pauses.
            if (current instanceof ConcurrentMessageListenerContainer<?, ?> concurrent) {
                var children = concurrent.getContainers();
                if (children.isEmpty()) return State.MISSING;
                for (var child : children) {
                    if (!child.isRunning()) return State.STOPPED;
                    if (child.isPauseRequested() || child.isContainerPaused()) return State.PAUSED;
                }
            }
            return State.RUNNING;
        } catch (RuntimeException failure) {
            return State.UNKNOWN;
        }
    }

    @Override public Health health() {
        State state = state();
        return (state == State.DISABLED || state == State.RUNNING ? Health.up() : Health.down())
                .withDetail("state", state.name()).build();
    }
}
