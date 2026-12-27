package com.example.realtime.transfer.messaging.consumer;

import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.springframework.kafka.listener.CommonContainerStoppingErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;

import java.util.List;
import java.util.Objects;

/**
 * Stops the container exactly as before, without acknowledging the failed record, and asks for a
 * bounded automatic restart. Only stops that come through here are restarted; a container that an
 * operator or the application stops is left alone.
 */
final class RestartingContainerStoppingErrorHandler extends CommonContainerStoppingErrorHandler {

    private final TransferConsumerRestarts restarts;

    RestartingContainerStoppingErrorHandler(TransferConsumerRestarts restarts) {
        this.restarts = Objects.requireNonNull(restarts, "restarts");
    }

    TransferConsumerRestarts restarts() {
        return restarts;
    }

    @Override
    public void handleRemaining(Exception thrownException, List<ConsumerRecord<?, ?>> records,
            Consumer<?, ?> consumer, MessageListenerContainer container) {
        restarts.stopping(thrownException, records.isEmpty() ? null : records.getFirst());
        super.handleRemaining(thrownException, records, consumer, container);
    }

    @Override
    public void handleOtherException(Exception thrownException, Consumer<?, ?> consumer,
            MessageListenerContainer container, boolean batchListener) {
        restarts.stopping(thrownException);
        super.handleOtherException(thrownException, consumer, container, batchListener);
    }

    @Override
    public void handleBatch(Exception thrownException, ConsumerRecords<?, ?> data, Consumer<?, ?> consumer,
            MessageListenerContainer container, Runnable invokeListener) {
        restarts.stopping(thrownException);
        super.handleBatch(thrownException, data, consumer, container, invokeListener);
    }
}
