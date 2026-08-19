package com.example.realtime.transfer.messaging.producer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import com.example.realtime.transfer.messaging.exception.KafkaPublishException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class TransferCommandProducer {

    private final KafkaTemplate<String, TransferCommand> kafkaTemplate;
    private final String topicName;
    private final Duration sendTimeout;

    public TransferCommandProducer(
            KafkaTemplate<String, TransferCommand> kafkaTemplate,
            @Value("${app.kafka.topics.transfer-command}") String topicName,
            @Value("${app.kafka.producer.send-timeout}") Duration sendTimeout
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.topicName = topicName;
        this.sendTimeout = sendTimeout;
    }

    public void publish(TransferCommand command) {
        Objects.requireNonNull(command, "command must not be null");

        String key = command.sourceAccountId().toString();

        try {
            kafkaTemplate.send(topicName, key, command)
                    .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new KafkaPublishException(exception);
        } catch (ExecutionException | TimeoutException | KafkaException exception) {
            throw new KafkaPublishException(exception);
        }
    }
}