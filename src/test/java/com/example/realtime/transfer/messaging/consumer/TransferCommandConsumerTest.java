package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TransferCommandConsumerTest {

    @Mock
    private TransferCommandHandler handler;

    @Mock
    private Acknowledgment acknowledgment;

    @Test
    void acknowledgesAfterHandlerCompletesSuccessfully() {
        TransferCommand command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);

        consumer.consume(command, acknowledgment);

        InOrder inOrder = inOrder(handler, acknowledgment);
        inOrder.verify(handler).handle(command);
        inOrder.verify(acknowledgment).acknowledge();
    }

    @Test
    void doesNotAcknowledgeWhenHandlerFails() {
        TransferCommand command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);
        RuntimeException failure = new RuntimeException("settlement failed");
        doThrow(failure).when(handler).handle(command);

        assertThatThrownBy(() -> consumer.consume(command, acknowledgment))
                .isSameAs(failure);

        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void retryableFailureStillPropagatesWithoutRetryOrAckUntilRecoveryIsConnected() {
        TransferCommand command = createCommand();
        TransferCommandConsumer consumer = new TransferCommandConsumer(handler);
        RuntimeException failure = new RuntimeException(new SQLException("deadlock", "40P01"));
        doThrow(failure).when(handler).handle(command);

        assertThatThrownBy(() -> consumer.consume(command, acknowledgment)).isSameAs(failure);

        verify(handler).handle(command);
        verify(acknowledgment, never()).acknowledge();
    }

    private TransferCommand createCommand() {
        return new TransferCommand(
                UUID.randomUUID(),
                1L,
                2L,
                new BigDecimal("10000.00")
        );
    }
}
