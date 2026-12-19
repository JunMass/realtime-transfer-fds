package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.ConcurrentKafkaListenerContainerFactoryConfigurer;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KafkaConsumerErrorConfigurationTest {

    private static final String PROPERTY = TransferConsumerRestarts.DELAYS_PROPERTY;

    @Test
    void delaysAreReadFromACommaListOrAYamlList() {
        assertThat(KafkaConsumerErrorConfiguration.restartDelays(new MockEnvironment()
                .withProperty(PROPERTY, "30s,2m,10m")))
                .containsExactly(Duration.ofSeconds(30), Duration.ofMinutes(2), Duration.ofMinutes(10));
        assertThat(KafkaConsumerErrorConfiguration.restartDelays(new MockEnvironment()
                .withProperty(PROPERTY + "[0]", "5s").withProperty(PROPERTY + "[1]", "1m")))
                .containsExactly(Duration.ofSeconds(5), Duration.ofMinutes(1));
    }

    @Test
    void anEmptyOrMissingValueSwitchesRestartsOff() {
        assertThat(KafkaConsumerErrorConfiguration.restartDelays(new MockEnvironment().withProperty(PROPERTY, "")))
                .isEmpty();
        assertThat(KafkaConsumerErrorConfiguration.restartDelays(new MockEnvironment())).isEmpty();
    }

    @Test
    void settlementContainerStillStopsButReportsTheStopForARestart() {
        @SuppressWarnings("unchecked")
        ConsumerFactory<Object, Object> consumerFactory = mock(ConsumerFactory.class);
        when(consumerFactory.getConfigurationProperties()).thenReturn(Map.of());
        var restarts = TransferConsumerRestarts.off();

        var factory = new KafkaConsumerErrorConfiguration().transferCommandKafkaListenerContainerFactory(
                mock(ConcurrentKafkaListenerContainerFactoryConfigurer.class), consumerFactory,
                mock(KafkaTopicIds.class), restarts);

        assertThat(factory).extracting("commonErrorHandler")
                .isInstanceOfSatisfying(RestartingContainerStoppingErrorHandler.class,
                        handler -> assertThat(handler.restarts()).isSameAs(restarts));
    }

    @Test
    void failedRecordStopsTheContainerWithoutSeekingPastItAndSchedulesOneRestart() {
        // Spring Kafka 4 stops "abnormally" by default; the restart below does not depend on which stop it is.
        var waiting = new CompletableFuture<Void>();
        var restarts = new TransferConsumerRestarts(List.of(Duration.ofSeconds(30)), () -> null,
                (task, delay) -> waiting, Clock.systemUTC(), () -> { });
        var handler = new RestartingContainerStoppingErrorHandler(restarts);
        MessageListenerContainer container = mock(MessageListenerContainer.class);
        ConsumerRecord<?, ?> record = new ConsumerRecord<>("transfer-command", 0, 7, null, new byte[0]);

        assertThatThrownBy(() -> handler.handleRemaining(new IllegalStateException("unknown"),
                List.of(record), mock(Consumer.class), container))
                .isInstanceOf(KafkaException.class)
                .hasMessage("Stopped container");

        verify(container, timeout(1000)).stopAbnormally(any(Runnable.class));
        assertThat(handler.seeksAfterHandling()).isTrue();
        assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.SCHEDULED);
    }

    @Test
    void failureOutsideTheListenerAlsoStopsAndSchedulesARestart() {
        var restarts = new TransferConsumerRestarts(List.of(Duration.ofSeconds(30)), () -> null,
                (task, delay) -> new CompletableFuture<Void>(), Clock.systemUTC(), () -> { });
        var handler = new RestartingContainerStoppingErrorHandler(restarts);
        MessageListenerContainer container = mock(MessageListenerContainer.class);

        assertThatThrownBy(() -> handler.handleOtherException(new IllegalStateException("commit timed out"),
                mock(Consumer.class), container, false))
                .isInstanceOf(KafkaException.class);

        verify(container, timeout(1000)).stopAbnormally(any(Runnable.class));
        assertThat(restarts.observe().status()).isEqualTo(TransferConsumerRestarts.Status.SCHEDULED);
    }
}
