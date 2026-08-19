package com.example.realtime.transfer.messaging.consumer;

import com.example.realtime.transfer.messaging.command.TransferCommand;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(
        prefix = "app.kafka.consumer.transfer-command",
        name = "enabled",
        havingValue = "true"
)
public class TransferCommandConsumer {

    private final TransferCommandHandler handler;

    public TransferCommandConsumer(TransferCommandHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.transfer-command}",
            groupId = "${spring.kafka.consumer.group-id}"
    )
    public void consume(
            TransferCommand command,
            Acknowledgment acknowledgment
    ) {
        handler.handle(command);
        acknowledgment.acknowledge();
    }
}
