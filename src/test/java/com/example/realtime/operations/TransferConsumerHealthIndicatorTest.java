package com.example.realtime.operations;

import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Status;
import org.springframework.kafka.listener.ConcurrentMessageListenerContainer;
import org.springframework.kafka.listener.KafkaMessageListenerContainer;
import org.springframework.kafka.listener.MessageListenerContainer;
import java.util.List;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransferConsumerHealthIndicatorTest {
    @Test void disabledDoesNotLookUpOrStartContainer() {
        var indicator = new TransferConsumerHealthIndicator(false, () -> { throw new AssertionError(); });
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.DISABLED);
    }

    @Test void missingStoppedRunningAndPausedAreDistinct() {
        assertThat(new TransferConsumerHealthIndicator(true, () -> null).health().getStatus()).isEqualTo(Status.DOWN);
        var container = mock(MessageListenerContainer.class);
        var indicator = new TransferConsumerHealthIndicator(true, () -> container);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.STOPPED);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        when(container.isRunning()).thenReturn(true);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.RUNNING);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.UP);
        when(container.isPauseRequested()).thenReturn(true);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.PAUSED);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        when(container.isPauseRequested()).thenReturn(false);
        when(container.isContainerPaused()).thenReturn(true);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.PAUSED);
        verify(container, never()).start();
        verify(container, never()).stop();
    }

    @Test void lookupFailureIsDownWithoutExceptionDetails() {
        var indicator = new TransferConsumerHealthIndicator(true, () -> { throw new IllegalStateException("secret"); });
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        assertThat(indicator.health().getDetails()).containsEntry("state", "UNKNOWN");
        assertThat(indicator.health().toString()).doesNotContain("secret");
    }

    @SuppressWarnings("unchecked")
    @Test void parentRunningDoesNotHideMissingOrStoppedOrPausedChild() {
        ConcurrentMessageListenerContainer<Object, Object> parent = mock(ConcurrentMessageListenerContainer.class);
        KafkaMessageListenerContainer<Object, Object> child = mock(KafkaMessageListenerContainer.class);
        when(parent.isRunning()).thenReturn(true);
        when(parent.getContainers()).thenReturn(List.of());
        var indicator = new TransferConsumerHealthIndicator(true, () -> parent);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.MISSING);
        when(parent.getContainers()).thenReturn(List.of(child));
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.STOPPED);
        when(child.isRunning()).thenReturn(true);
        assertThat(indicator.state()).isEqualTo(TransferConsumerHealthIndicator.State.RUNNING);
        when(child.isPauseRequested()).thenReturn(true);
        assertThat(indicator.health().getStatus()).isEqualTo(Status.DOWN);
        verify(child, never()).start();
        verify(child, never()).stop();
    }
}
