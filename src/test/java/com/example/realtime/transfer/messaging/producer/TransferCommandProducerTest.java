package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.KafkaPublishException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferCommandProducerTest {

    private static final String TOPIC_NAME = "transfer-command";

    @Mock
    private KafkaTemplate<String, TransferCommand> kafkaTemplate;

    private TransferCommandProducer producer;

    @BeforeEach
    void setUp() {
        producer = new TransferCommandProducer(
                kafkaTemplate,
                TOPIC_NAME,
                Duration.ofSeconds(1)
        );
    }

    @AfterEach
    void clearInterruptedStatus() {
        Thread.interrupted();
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishesCommandUsingSourceAccountIdAsKey() {
        TransferCommand command = command();
        SendResult<String, TransferCommand> sendResult = mock(SendResult.class);
        when(kafkaTemplate.send(TOPIC_NAME, "1", command))
                .thenReturn(CompletableFuture.completedFuture(sendResult));

        producer.publish(command);

        verify(kafkaTemplate).send(TOPIC_NAME, "1", command);
    }

    @Test
    void rejectsNullCommand() {
        assertThatThrownBy(() -> producer.publish(null))
                .isInstanceOf(NullPointerException.class)
                .hasMessage("command must not be null");
    }

    @Test
    void wrapsAsynchronousPublishFailure() {
        TransferCommand command = command();
        CompletableFuture<SendResult<String, TransferCommand>> failed =
                CompletableFuture.failedFuture(new KafkaException("broker unavailable"));
        when(kafkaTemplate.send(TOPIC_NAME, "1", command)).thenReturn(failed);

        assertThatThrownBy(() -> producer.publish(command))
                .isInstanceOf(KafkaPublishException.class)
                .hasMessage("Kafka 메시지 발행에 실패했습니다.")
                .hasCauseInstanceOf(ExecutionException.class);
    }

    @Test
    void wrapsImmediateKafkaFailure() {
        TransferCommand command = command();
        KafkaException kafkaException = new KafkaException("producer closed");
        when(kafkaTemplate.send(TOPIC_NAME, "1", command)).thenThrow(kafkaException);

        assertThatThrownBy(() -> producer.publish(command))
                .isInstanceOf(KafkaPublishException.class)
                .hasMessage("Kafka 메시지 발행에 실패했습니다.")
                .hasCause(kafkaException);
    }

    @Test
    void timesOutWhileWaitingForBrokerAcknowledgement() {
        TransferCommand command = command();
        producer = new TransferCommandProducer(
                kafkaTemplate,
                TOPIC_NAME,
                Duration.ofMillis(10)
        );
        when(kafkaTemplate.send(TOPIC_NAME, "1", command))
                .thenReturn(new CompletableFuture<>());

        assertThatThrownBy(() -> producer.publish(command))
                .isInstanceOf(KafkaPublishException.class)
                .hasCauseInstanceOf(TimeoutException.class);
    }

    @Test
    void restoresInterruptedStatus() {
        TransferCommand command = command();
        when(kafkaTemplate.send(TOPIC_NAME, "1", command))
                .thenReturn(new CompletableFuture<>());
        Thread.currentThread().interrupt();

        assertThatThrownBy(() -> producer.publish(command))
                .isInstanceOf(KafkaPublishException.class)
                .hasMessage("Kafka 메시지 발행에 실패했습니다.");
        assertThat(Thread.currentThread().isInterrupted()).isTrue();
    }

    private TransferCommand command() {
        return new TransferCommand(
                UUID.fromString("6a8f4bd1-4c37-4b45-87fd-0de43e0bc190"),
                1L,
                2L,
                new BigDecimal("50000.00")
        );
    }
}
