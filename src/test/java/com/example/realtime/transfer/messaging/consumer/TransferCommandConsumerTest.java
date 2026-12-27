package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TransferCommandConsumerTest {

    @Mock
    private TransferRecordProcessor handler;

    @Mock
    private Acknowledgment acknowledgment;

    @Test
    void acknowledgesAfterHandlerCompletesSuccessfully() {
        var command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);

        consumer.consume(command, acknowledgment);

        InOrder inOrder = inOrder(handler, acknowledgment);
        inOrder.verify(handler).process(command);
        inOrder.verify(acknowledgment).acknowledge();
    }

    @Test
    void doesNotAcknowledgeWhenHandlerFails() {
        var command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);
        RuntimeException failure = new RuntimeException("settlement failed");
        doThrow(failure).when(handler).process(command);

        assertThatThrownBy(() -> consumer.consume(command, acknowledgment))
                .isSameAs(failure);

        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void consumerDoesNotRetryProcessorFailuresOrAcknowledgeThem() {
        var command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);
        RuntimeException failure = new RuntimeException(new SQLException("deadlock", "40P01"));
        doThrow(failure).when(handler).process(command);

        assertThatThrownBy(() -> consumer.consume(command, acknowledgment)).isSameAs(failure);

        verify(handler).process(command);
        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void reportsProgressOnlyAfterTheRecordIsAcknowledged() {
        var command = createCommand();
        TransferConsumerRestarts restarts = mock(TransferConsumerRestarts.class);
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler, restarts);

        consumer.consume(command, acknowledgment);

        InOrder inOrder = inOrder(handler, acknowledgment, restarts);
        inOrder.verify(handler).process(command);
        inOrder.verify(acknowledgment).acknowledge();
        inOrder.verify(restarts).processed(command, 0L);
    }

    @Test
    void failedRecordIsNotProgress() {
        var command = createCommand();
        TransferConsumerRestarts restarts = mock(TransferConsumerRestarts.class);
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler, restarts);
        doThrow(new IllegalStateException("unknown")).when(handler).process(command);

        assertThatThrownBy(() -> consumer.consume(command, acknowledgment))
                .isInstanceOf(IllegalStateException.class);

        verify(restarts, never()).processed(command, 0L);
    }

    private ConsumerRecord<byte[], byte[]> createCommand() {
        return new ConsumerRecord<>("transfer-command", 0, 0, null, new byte[0]);
    }
}
